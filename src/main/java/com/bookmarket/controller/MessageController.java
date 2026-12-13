package com.bookmarket.controller;

import com.bookmarket.entity.User;
import com.bookmarket.entity.UserMessage;
import com.bookmarket.exception.BizException;
import com.bookmarket.interceptor.LoginInterceptor;
import com.bookmarket.service.MessageService;
import com.bookmarket.util.PageResult;
import com.bookmarket.util.Result;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.Map;

/**
 * 站内消息控制器（个人用户端消息中心）
 *
 * <p>业务事件通知（下单/支付/取消/售后）的分页查看、未读筛选、
 * 标记已读与导航栏未读角标统计。</p>
 *
 * @author book-market
 */
@Controller
@RequiredArgsConstructor
public class MessageController {

    /** 消息业务层 */
    private final MessageService messageService;

    /**
     * 消息中心页面
     *
     * @param session 会话对象
     * @param model   视图模型
     * @return 消息中心视图名
     */
    @GetMapping("/user/message")
    public String messagePage(HttpSession session, Model model) {
        model.addAttribute("userId", currentUser(session).getId());
        return "user-message";
    }

    /**
     * 消息列表接口（分页，可选仅看未读）
     *
     * @param page       页码
     * @param unreadOnly 是否仅看未读
     * @param session    会话对象
     * @return 消息分页结果
     */
    @GetMapping("/user/message/api/list")
    @ResponseBody
    public Result<PageResult<UserMessage>> list(@RequestParam(value = "page", defaultValue = "1") int page,
                                                @RequestParam(value = "unreadOnly", defaultValue = "false") boolean unreadOnly,
                                                HttpSession session) {
        return Result.success(messageService.pageByUser(currentUser(session).getId(), unreadOnly, page, 10));
    }

    /**
     * 未读消息数接口（导航栏角标轮询）
     *
     * @param session 会话对象
     * @return 未读数
     */
    @GetMapping("/user/message/api/unread-count")
    @ResponseBody
    public Result<Map<String, Long>> unreadCount(HttpSession session) {
        long count = messageService.unreadCount(currentUser(session).getId());
        return Result.success(Map.of("count", count));
    }

    /**
     * 标记单条消息已读接口
     *
     * @param params  参数（id）
     * @param session 会话对象
     * @return 统一响应
     */
    @PostMapping("/user/message/api/read")
    @ResponseBody
    public Result<Void> read(@RequestBody Map<String, Long> params, HttpSession session) {
        Long id = params.get("id");
        if (id == null) {
            throw new BizException(400, "消息ID不能为空");
        }
        messageService.markRead(currentUser(session).getId(), id);
        return Result.success(null);
    }

    /**
     * 全部标记已读接口
     *
     * @param session 会话对象
     * @return 统一响应
     */
    @PostMapping("/user/message/api/read-all")
    @ResponseBody
    public Result<Void> readAll(HttpSession session) {
        messageService.markAllRead(currentUser(session).getId());
        return Result.success(null);
    }

    /* ==================== 私有辅助方法 ==================== */

    /**
     * 从 Session 获取当前登录用户（未登录抛 401）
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
