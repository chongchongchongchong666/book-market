package com.bookmarket.controller;

import com.bookmarket.dto.OrderSubmitForm;
import com.bookmarket.entity.User;
import com.bookmarket.exception.BizException;
import com.bookmarket.interceptor.LoginInterceptor;
import com.bookmarket.service.OrderService;
import com.bookmarket.util.PageResult;
import com.bookmarket.util.Result;
import com.bookmarket.vo.OrderDetailVO;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 订单控制器
 *
 * <p>负责「购物车批量结算提交订单」与「我的订单」查询。
 * 提交订单仅传购物车勾选项，金额由后端统一计算。</p>
 *
 * @author book-market
 */
@Controller
@RequiredArgsConstructor
public class OrderController {

    /** 订单业务层（构造器注入） */
    private final OrderService orderService;

    /**
     * 提交订单接口（JSON）：@Valid 触发表单校验
     *
     * @param form    订单提交表单（勾选项 + 收货信息）
     * @param session 会话对象
     * @return 统一响应（返回订单ID）
     */
    @PostMapping("/order/submit")
    @ResponseBody
    public Result<Map<String, Long>> submit(@Valid @RequestBody OrderSubmitForm form, HttpSession session) {
        User user = currentUser(session);
        Long orderId = orderService.submit(user.getId(), form);
        return Result.success("下单成功", Map.of("orderId", orderId));
    }

    /**
     * 我的订单页面（仅本人订单，服务端分页 + 状态筛选 + 关键词搜索）
     *
     * @param page    页码（默认第 1 页）
     * @param status  状态筛选（空=全部）
     * @param keyword 关键词（订单号/商品名称）
     * @param session 会话对象
     * @param model   视图模型
     * @return 订单列表视图名
     */
    @GetMapping("/order/list")
    public String orderList(@RequestParam(value = "page", defaultValue = "1") int page,
                            @RequestParam(value = "status", required = false) String status,
                            @RequestParam(value = "keyword", required = false) String keyword,
                            HttpSession session, Model model) {
        User user = currentUser(session);
        PageResult<OrderDetailVO> pageResult = orderService.pageByUser(user.getId(), status, keyword, page, 10);
        model.addAttribute("orders", pageResult.getList());
        model.addAttribute("pageResult", pageResult);
        // 状态筛选与关键词回填（分页导航保持筛选条件）
        model.addAttribute("status", status);
        model.addAttribute("keyword", keyword);
        return "order-list";
    }

    /**
     * 订单详情页面（越权访问返回 404 提示）
     *
     * @param id      订单ID
     * @param session 会话对象
     * @param model   视图模型
     * @return 订单详情视图名
     */
    @GetMapping("/order/{id}")
    public String orderDetail(@PathVariable("id") Long id, HttpSession session, Model model) {
        User user = currentUser(session);
        model.addAttribute("detail", orderService.detail(user.getId(), id));
        return "order-detail";
    }

    /**
     * 取消订单接口（仅待支付订单）
     *
     * @param params  参数（orderId）
     * @param session 会话对象
     * @return 统一响应
     */
    @PostMapping("/order/api/cancel")
    @ResponseBody
    public Result<Void> cancel(@RequestBody Map<String, Long> params, HttpSession session) {
        Long orderId = params.get("orderId");
        if (orderId == null) {
            throw new BizException(400, "订单ID不能为空");
        }
        orderService.cancel(currentUser(session).getId(), orderId);
        return Result.success(null);
    }

    /**
     * 确认收货接口（仅已支付订单）
     *
     * @param params  参数（orderId）
     * @param session 会话对象
     * @return 统一响应
     */
    @PostMapping("/order/api/confirm")
    @ResponseBody
    public Result<Void> confirm(@RequestBody Map<String, Long> params, HttpSession session) {
        Long orderId = params.get("orderId");
        if (orderId == null) {
            throw new BizException(400, "订单ID不能为空");
        }
        orderService.confirmReceive(currentUser(session).getId(), orderId);
        return Result.success(null);
    }

    /**
     * 删除订单接口（仅已取消/已完成订单）
     *
     * @param params  参数（orderId）
     * @param session 会话对象
     * @return 统一响应
     */
    @PostMapping("/order/api/delete")
    @ResponseBody
    public Result<Void> delete(@RequestBody Map<String, Long> params, HttpSession session) {
        Long orderId = params.get("orderId");
        if (orderId == null) {
            throw new BizException(400, "订单ID不能为空");
        }
        orderService.deleteOrder(currentUser(session).getId(), orderId);
        return Result.success(null);
    }

    /**
     * 再来一单接口（订单商品重新加入购物车）
     *
     * @param params  参数（orderId）
     * @param session 会话对象
     * @return 加入结果（added/skipped）
     */
    @PostMapping("/order/api/rebuy")
    @ResponseBody
    public Result<Map<String, Integer>> rebuy(@RequestBody Map<String, Long> params, HttpSession session) {
        Long orderId = params.get("orderId");
        if (orderId == null) {
            throw new BizException(400, "订单ID不能为空");
        }
        return Result.success(orderService.rebuy(currentUser(session).getId(), orderId));
    }

    /* ==================== 私有辅助方法 ==================== */

    /**
     * 从 Session 获取当前登录用户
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
