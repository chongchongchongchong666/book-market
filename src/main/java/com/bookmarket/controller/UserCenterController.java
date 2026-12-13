package com.bookmarket.controller;

import com.bookmarket.entity.User;
import com.bookmarket.exception.BizException;
import com.bookmarket.interceptor.LoginInterceptor;
import com.bookmarket.service.UserService;
import com.bookmarket.util.Result;
import com.bookmarket.vo.UserOverviewVO;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.Map;

/**
 * 个人中心控制器（个人资料 / 修改密码 / 数据概览）
 *
 * <p>个人用户端核心入口：资料编辑、密码修改、我的资产概览
 * （订单数 / 收藏数 / 未读消息数 / 地址数），并聚合地址簿、收藏夹、
 * 浏览历史、消息中心、意见反馈等个人功能导航。</p>
 *
 * @author book-market
 */
@Controller
@RequiredArgsConstructor
public class UserCenterController {

    /** 用户业务层（资料 / 密码 / 概览） */
    private final UserService userService;

    /**
     * 个人中心页面（资料编辑 + 修改密码 + 数据概览）
     *
     * @param session 会话对象
     * @param model   视图模型
     * @return 个人中心视图名
     */
    @GetMapping("/user/center")
    public String center(HttpSession session, Model model) {
        User user = currentUser(session);
        model.addAttribute("user", user);
        model.addAttribute("overview", userService.overview(user.getId()));
        return "user-center";
    }

    /**
     * 更新个人资料接口（昵称/邮箱/手机）
     *
     * @param params  参数（nickname/email/phone）
     * @param session 会话对象
     * @return 更新后的用户信息
     */
    @PostMapping("/user/api/profile")
    @ResponseBody
    public Result<User> updateProfile(@RequestBody Map<String, String> params, HttpSession session) {
        User user = currentUser(session);
        // 业务校验与持久化（昵称 2~30 字、邮箱/手机格式）
        User updated = userService.updateProfile(user.getId(),
                params.get("nickname"), params.get("email"), params.get("phone"));
        // 同步刷新会话中的登录态（导航栏昵称实时生效）
        session.setAttribute(LoginInterceptor.SESSION_USER_KEY, updated);
        return Result.success(updated);
    }

    /**
     * 修改密码接口（旧密码校验 + 新密码加密落库）
     *
     * @param params  参数（oldPassword/newPassword）
     * @param session 会话对象
     * @return 统一响应
     */
    @PostMapping("/user/api/password")
    @ResponseBody
    public Result<Void> changePassword(@RequestBody Map<String, String> params, HttpSession session) {
        User user = currentUser(session);
        userService.changePassword(user.getId(), params.get("oldPassword"), params.get("newPassword"));
        return Result.success(null);
    }

    /**
     * 数据概览接口（订单/收藏/未读消息/地址计数）
     *
     * @param session 会话对象
     * @return 概览数据
     */
    @GetMapping("/user/api/overview")
    @ResponseBody
    public Result<UserOverviewVO> overviewApi(HttpSession session) {
        return Result.success(userService.overview(currentUser(session).getId()));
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
