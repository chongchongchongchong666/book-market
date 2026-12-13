package com.bookmarket.controller;

import com.bookmarket.entity.ReturnOrder;
import com.bookmarket.entity.User;
import com.bookmarket.exception.BizException;
import com.bookmarket.interceptor.LoginInterceptor;
import com.bookmarket.service.ReturnService;
import com.bookmarket.util.PageResult;
import com.bookmarket.util.Result;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 用户退货退款接口控制器
 *
 * <p>面向普通用户：提交退货申请（原因+凭证）、查询本人退货进度。
 * 审核权限归流水管理员（/finance/**），本控制器不做审核。</p>
 *
 * @author book-market
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/return")
public class ReturnController {

    /** 退货退款业务层 */
    private final ReturnService returnService;

    /**
     * 提交退货退款申请接口
     *
     * @param params  参数（orderId / reason / evidence）
     * @param session 会话对象
     * @return 退货单信息
     */
    @PostMapping("/apply")
    public Result<ReturnOrder> apply(@RequestBody Map<String, String> params, HttpSession session) {
        User user = currentUser(session);
        // 参数健壮性：订单ID缺失/非法、凭证地址过长均返回 400（而非 500）
        Long orderId = parseOrderId(params.get("orderId"));
        String evidence = params.get("evidence");
        if (evidence != null && evidence.length() > 500) {
            throw new BizException(400, "退货凭证地址过长");
        }
        ReturnOrder record = returnService.apply(orderId, params.get("reason"), evidence, user);
        return Result.success("退货申请已提交，请等待流水管理员审核", record);
    }

    /**
     * 我的退货申请列表接口
     *
     * @param page    页码
     * @param session 会话对象
     * @return 退货单分页
     */
    @GetMapping("/my")
    public Result<PageResult<ReturnOrder>> my(@RequestParam(value = "page", defaultValue = "1") int page,
                                              HttpSession session) {
        User user = currentUser(session);
        return Result.success(returnService.listByUser(user.getId(), page, 10));
    }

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

    /**
     * 安全解析订单ID（缺失或非数字返回 400，避免 NumberFormatException 落到 500）
     *
     * @param raw 原始字符串
     * @return 订单ID
     */
    private Long parseOrderId(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BizException(400, "订单ID不能为空");
        }
        try {
            return Long.valueOf(raw.trim());
        } catch (NumberFormatException e) {
            throw new BizException(400, "订单ID格式错误");
        }
    }
}
