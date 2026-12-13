package com.bookmarket.controller;

import com.bookmarket.entity.ReturnOrder;
import com.bookmarket.entity.User;
import com.bookmarket.exception.BizException;
import com.bookmarket.interceptor.LoginInterceptor;
import com.bookmarket.service.ReturnService;
import com.bookmarket.service.StatsService;
import com.bookmarket.util.PageResult;
import com.bookmarket.util.Result;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 流水管理员专属控制器（数据统计 + 退货退款审核 + 报表导出）
 *
 * <p>权限说明：/finance/** 路由仅开放给流水管理员（FINANCE 角色），
 * 普通管理员与普通用户均被拦截器拒绝（403），
 * 实现「仅专属流水管理员可查看和操作流水统计与退货审核」的权限隔离。</p>
 *
 * @author book-market
 */
@Slf4j
@Controller
@RequiredArgsConstructor
@RequestMapping("/finance")
public class FinanceController {

    /** 流水统计业务层 */
    private final StatsService statsService;

    /** 退货退款业务层 */
    private final ReturnService returnService;

    /**
     * 流水数据看板页面（日统计 + 雷达图 + 退货审核 + 报表导出）
     *
     * @param session 会话对象
     * @param model   视图模型
     * @return 看板视图名
     */
    @GetMapping("")
    public String financePage(HttpSession session, Model model) {
        User user = currentUser(session);
        model.addAttribute("financeUser", user.getNickname() != null ? user.getNickname() : user.getUsername());
        return "finance";
    }

    /**
     * 按自然日销售统计接口
     *
     * @param start   开始日期（yyyy-MM-dd）
     * @param end     结束日期（yyyy-MM-dd）
     * @param session 会话对象
     * @return 每日统计行
     */
    @GetMapping("/api/daily")
    @ResponseBody
    public Result<List<Map<String, Object>>> daily(@RequestParam("start") String start,
                                                   @RequestParam("end") String end,
                                                   HttpSession session) {
        currentUser(session);
        return Result.success(statsService.dailyStats(start, end));
    }

    /**
     * 周期图书销量榜接口（销量最高/最低）
     *
     * @param start   开始日期
     * @param end     结束日期
     * @param top     返回条数
     * @param session 会话对象
     * @return top/bottom 双榜
     */
    @GetMapping("/api/rank")
    @ResponseBody
    public Result<Map<String, Object>> rank(@RequestParam("start") String start,
                                            @RequestParam("end") String end,
                                            @RequestParam(value = "top", defaultValue = "5") int top,
                                            HttpSession session) {
        currentUser(session);
        return Result.success(statsService.salesRank(start, end, top));
    }

    /**
     * 雷达图五维度运营指标接口
     *
     * @param start   开始日期
     * @param end     结束日期
     * @param session 会话对象
     * @return 五维度分值 + 原始指标
     */
    @GetMapping("/api/radar")
    @ResponseBody
    public Result<Map<String, Object>> radar(@RequestParam("start") String start,
                                             @RequestParam("end") String end,
                                             HttpSession session) {
        currentUser(session);
        return Result.success(statsService.radar(start, end));
    }

    /**
     * 退货退款流水列表接口（审核工作台）
     *
     * @param status  状态过滤（可空）
     * @param page    页码
     * @param session 会话对象
     * @return 退货单分页
     */
    @GetMapping("/api/returns")
    @ResponseBody
    public Result<PageResult<ReturnOrder>> returns(@RequestParam(value = "status", required = false) String status,
                                                   @RequestParam(value = "page", defaultValue = "1") int page,
                                                   HttpSession session) {
        currentUser(session);
        return Result.success(returnService.listPage(status, page, 10));
    }

    /**
     * 退货审核接口（通过自动退款 / 驳回）
     *
     * @param params  参数（returnId / approve / remark）
     * @param session 会话对象
     * @return 统一响应
     */
    @PostMapping("/api/return/audit")
    @ResponseBody
    public Result<Void> auditReturn(@RequestBody Map<String, Object> params, HttpSession session) {
        User user = currentUser(session);
        Long returnId = Long.valueOf(String.valueOf(params.get("returnId")));
        boolean approve = Boolean.parseBoolean(String.valueOf(params.get("approve")));
        String remark = params.get("remark") == null ? null : String.valueOf(params.get("remark"));
        returnService.audit(returnId, approve, remark, user);
        return Result.success(approve ? "审核通过，退款已自动完成" : "退货申请已驳回");
    }

    /**
     * 统计报表 Excel 导出接口
     *
     * @param start    开始日期
     * @param end      结束日期
     * @param session  会话对象
     * @param response HTTP 响应（Excel 下载流）
     */
    @GetMapping("/api/export")
    public void export(@RequestParam("start") String start,
                       @RequestParam("end") String end,
                       HttpSession session, HttpServletResponse response) {
        currentUser(session);
        statsService.exportExcel(start, end, response);
    }

    /* ==================== 用户维度购买明细（按用户拆分导出） ==================== */

    /**
     * 用户维度购买分组列表接口（每位用户的订单数/消费总额/联系方式）
     *
     * @param start   开始日期
     * @param end     结束日期
     * @param session 会话对象
     * @return 用户购买分组行
     */
    @GetMapping("/api/purchases/users")
    @ResponseBody
    public Result<List<Map<String, Object>>> purchaseUsers(@RequestParam("start") String start,
                                                           @RequestParam("end") String end,
                                                           HttpSession session) {
        currentUser(session);
        return Result.success(statsService.purchaseUsers(start, end));
    }

    /**
     * 单个用户购买明细查询接口（图书单价/数量/小计/用户信息/订单号/创建时间）
     *
     * @param userId  用户ID
     * @param start   开始日期
     * @param end     结束日期
     * @param session 会话对象
     * @return 该用户购买明细行
     */
    @GetMapping("/api/purchases/user/{userId}")
    @ResponseBody
    public Result<List<Map<String, Object>>> userPurchases(@PathVariable("userId") Long userId,
                                                           @RequestParam("start") String start,
                                                           @RequestParam("end") String end,
                                                           HttpSession session) {
        currentUser(session);
        return Result.success(statsService.userPurchases(userId, start, end));
    }

    /**
     * 单个用户独立 Excel 明细导出接口（一位用户一份文件）
     *
     * @param userId   用户ID
     * @param start    开始日期
     * @param end      结束日期
     * @param session  会话对象
     * @param response HTTP 响应（Excel 下载流）
     */
    @GetMapping("/api/export/user/{userId}")
    public void exportUser(@PathVariable("userId") Long userId,
                           @RequestParam("start") String start,
                           @RequestParam("end") String end,
                           HttpSession session, HttpServletResponse response) {
        currentUser(session);
        statsService.exportUserExcel(userId, start, end, response);
    }

    /**
     * 全量用户明细 ZIP 导出接口（每位用户一份独立 Excel，不合并）
     *
     * @param start    开始日期
     * @param end      结束日期
     * @param session  会话对象
     * @param response HTTP 响应（ZIP 下载流）
     */
    @GetMapping("/api/export/users")
    public void exportAllUsers(@RequestParam("start") String start,
                               @RequestParam("end") String end,
                               HttpSession session, HttpServletResponse response) {
        currentUser(session);
        statsService.exportAllUsersZip(start, end, response);
    }

    /* ==================== 私有辅助方法 ==================== */

    /**
     * 从 Session 获取当前登录用户（流水管理员）
     *
     * @param session 会话对象
     * @return 当前用户
     */
    private User currentUser(HttpSession session) {
        User user = (User) session.getAttribute(LoginInterceptor.SESSION_USER_KEY);
        if (user == null) {
            throw new BizException(401, "请先登录");
        }
        return user;
    }
}
