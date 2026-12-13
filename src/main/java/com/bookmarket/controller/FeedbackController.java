package com.bookmarket.controller;

import com.bookmarket.entity.User;
import com.bookmarket.entity.UserFeedback;
import com.bookmarket.exception.BizException;
import com.bookmarket.interceptor.LoginInterceptor;
import com.bookmarket.service.FeedbackService;
import com.bookmarket.util.Result;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.List;
import java.util.Map;

/**
 * 意见反馈控制器（个人用户端）
 *
 * <p>用户提交建议/问题（10~500 字，联系方式选填），
 * 并可查看我的反馈处理进度与管理员回复。</p>
 *
 * @author book-market
 */
@Controller
@RequiredArgsConstructor
public class FeedbackController {

    /** 反馈业务层 */
    private final FeedbackService feedbackService;

    /**
     * 意见反馈页面（提交 + 我的反馈记录）
     *
     * @param session 会话对象
     * @param model   视图模型
     * @return 意见反馈视图名
     */
    @GetMapping("/user/feedback")
    public String feedbackPage(HttpSession session, Model model) {
        model.addAttribute("feedbacks", feedbackService.listByUser(currentUser(session).getId()));
        return "user-feedback";
    }

    /**
     * 提交反馈接口（提交后三类管理员均收到站内消息）
     *
     * @param params  参数（category / content / contact）
     * @param session 会话对象
     * @return 反馈记录
     */
    @PostMapping("/user/feedback/api/submit")
    @ResponseBody
    public Result<UserFeedback> submit(@RequestBody Map<String, String> params, HttpSession session) {
        UserFeedback feedback = feedbackService.submit(currentUser(session).getId(),
                params.get("category"), params.get("content"), params.get("contact"));
        return Result.success("感谢您的反馈，我们会认真处理", feedback);
    }

    /**
     * 我的反馈列表接口
     *
     * @param session 会话对象
     * @return 反馈列表
     */
    @GetMapping("/user/feedback/api/list")
    @ResponseBody
    public Result<List<UserFeedback>> list(HttpSession session) {
        return Result.success(feedbackService.listByUser(currentUser(session).getId()));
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
