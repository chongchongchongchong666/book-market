package com.bookmarket.controller;

import com.bookmarket.entity.FeedbackOperateLog;
import com.bookmarket.entity.User;
import com.bookmarket.entity.UserFeedback;
import com.bookmarket.exception.BizException;
import com.bookmarket.interceptor.LoginInterceptor;
import com.bookmarket.service.FeedbackService;
import com.bookmarket.util.PageResult;
import com.bookmarket.util.Result;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.List;
import java.util.Map;

/**
 * 意见反馈审批管理控制器（管理端：ADMIN / MERCHANT / FINANCE 三类角色）
 *
 * <p>反馈审批台：查看全部反馈、按状态/分类/关键字筛选、审批通过/驳回、
 * 操作日志追溯、待办统计。普通用户无权访问（LoginInterceptor 对 /manage/** 做角色鉴权）。</p>
 *
 * @author book-market
 */
@Controller
@RequestMapping("/manage/feedback")
@RequiredArgsConstructor
public class FeedbackManageController {

    /** 反馈审批业务层 */
    private final FeedbackService feedbackService;

    /**
     * 反馈审批台页面（列表 + 筛选 + 待办统计）
     *
     * @param session 会话对象
     * @param model   视图模型
     * @return 反馈审批台视图名
     */
    @GetMapping({"", "/"})
    public String page(HttpSession session, Model model) {
        User admin = currentUser(session);
        model.addAttribute("adminName", admin.getNickname());
        model.addAttribute("pendingCount", feedbackService.countPending());
        return "manage-feedback";
    }

    /**
     * 反馈分页列表接口（支持状态/分类/关键字筛选）
     *
     * @param status   状态筛选（可空：PENDING/APPROVED/REJECTED）
     * @param category 分类筛选（可空）
     * @param keyword  关键字（可空）
     * @param page     页码
     * @param pageSize 每页条数
     * @return 反馈分页结果
     */
    @GetMapping("/api/list")
    @ResponseBody
    public Result<PageResult<UserFeedback>> list(@RequestParam(required = false) String status,
                                                 @RequestParam(required = false) String category,
                                                 @RequestParam(required = false) String keyword,
                                                 @RequestParam(defaultValue = "1") int page,
                                                 @RequestParam(defaultValue = "10") int pageSize) {
        return Result.success(feedbackService.pageAll(status, category, keyword, page, pageSize));
    }

    /**
     * 待审批反馈数接口（管理端待办角标）
     *
     * @return 待审批反馈数
     */
    @GetMapping("/api/pending")
    @ResponseBody
    public Result<Long> pending() {
        return Result.success(feedbackService.countPending());
    }

    /**
     * 反馈操作日志接口（提交/审批全链路追溯）
     *
     * @param id 反馈ID
     * @return 操作日志列表（时间正序）
     */
    @GetMapping("/api/logs")
    @ResponseBody
    public Result<List<FeedbackOperateLog>> logs(@RequestParam Long id) {
        return Result.success(feedbackService.listLogs(id));
    }

    /**
     * 审批通过接口（写操作日志 + 自动通知反馈用户）
     *
     * @param params  参数（id / comment 通过意见）
     * @param session 会话对象
     * @return 更新后的反馈记录
     */
    @PostMapping("/api/approve")
    @ResponseBody
    public Result<UserFeedback> approve(@RequestBody Map<String, String> params, HttpSession session) {
        UserFeedback updated = feedbackService.approve(parseId(params), currentUser(session), params.get("comment"));
        return Result.success("审批通过，已通知反馈用户", updated);
    }

    /**
     * 审批驳回接口（写操作日志 + 自动通知反馈用户）
     *
     * @param params  参数（id / reason 驳回理由）
     * @param session 会话对象
     * @return 更新后的反馈记录
     */
    @PostMapping("/api/reject")
    @ResponseBody
    public Result<UserFeedback> reject(@RequestBody Map<String, String> params, HttpSession session) {
        UserFeedback updated = feedbackService.reject(parseId(params), currentUser(session), params.get("reason"));
        return Result.success("已驳回，已通知反馈用户", updated);
    }

    /* ==================== 私有辅助方法 ==================== */

    /**
     * 解析并校验反馈ID参数（异常边界：400）
     *
     * @param params 请求参数
     * @return 反馈ID
     */
    private Long parseId(Map<String, String> params) {
        try {
            return Long.valueOf(params.get("id"));
        } catch (Exception e) {
            throw new BizException(400, "参数错误：反馈ID无效");
        }
    }

    /**
     * 从 Session 获取当前登录管理员（未登录抛 401）
     *
     * @param session 会话对象
     * @return 当前管理员
     */
    private User currentUser(HttpSession session) {
        User user = (User) session.getAttribute(LoginInterceptor.SESSION_USER_KEY);
        if (user == null) {
            throw new BizException(401, "请先登录");
        }
        return user;
    }
}
