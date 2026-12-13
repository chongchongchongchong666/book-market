package com.bookmarket.controller;

import com.bookmarket.dto.RegisterForm;
import com.bookmarket.entity.User;
import com.bookmarket.exception.BizException;
import com.bookmarket.interceptor.LoginInterceptor;
import com.bookmarket.service.UserService;
import com.bookmarket.util.Result;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 认证控制器（注册 / 登录 / 退出）
 *
 * <p>登录成功后将用户写入 Session（LOGIN_USER），拦截器据此鉴权。</p>
 *
 * @author book-market
 */
@Controller
@RequiredArgsConstructor
public class AuthController {

    /** 用户业务层（构造器注入） */
    private final UserService userService;

    /**
     * 登录页面
     *
     * @return 登录视图名
     */
    @GetMapping("/login")
    public String loginPage() {
        return "login";
    }

    /**
     * 注册页面
     *
     * @return 注册视图名
     */
    @GetMapping("/register")
    public String registerPage() {
        return "register";
    }

    /**
     * 登录接口（JSON）
     *
     * <p>防会话固定（Session Fixation）：登录成功后先销毁旧会话再新建，
     * 避免攻击者预先持有的会话 ID 在登录后被提权。</p>
     *
     * @param params  登录参数（username/password）
     * @param request 请求对象（用于重建会话）
     * @return 统一响应（成功返回用户信息）
     */
    @PostMapping("/auth/login")
    @ResponseBody
    public Result<User> login(@RequestBody Map<String, String> params, HttpServletRequest request) {
        String username = params.get("username");
        String password = params.get("password");
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            throw new BizException(400, "账号和密码不能为空");
        }
        // 用户名/密码校验（BCrypt 比对在 Service 层完成）
        User user = userService.login(username.trim(), password);
        // 销毁旧会话（若存在）后新建会话，再写入登录态
        HttpSession oldSession = request.getSession(false);
        if (oldSession != null) {
            oldSession.invalidate();
        }
        HttpSession session = request.getSession(true);
        session.setAttribute(LoginInterceptor.SESSION_USER_KEY, user);
        return Result.success(user);
    }

    /**
     * 注册接口（JSON）：@Valid 触发 RegisterForm 上的校验注解
     *
     * @param form 注册表单
     * @return 统一响应
     */
    @PostMapping("/auth/register")
    @ResponseBody
    public Result<User> register(@Valid @RequestBody RegisterForm form) {
        User user = userService.register(form);
        return Result.success("注册成功，请登录", user);
    }

    /**
     * 退出登录：销毁会话并跳转首页
     *
     * <p>仅接受 POST：GET 退出可被第三方页面用 &lt;img src&gt; 等方式跨站触发（CSRF 登出）。</p>
     *
     * @param session 会话对象
     * @return 首页重定向
     */
    @PostMapping("/auth/logout")
    public String logout(HttpSession session) {
        session.invalidate();
        return "redirect:/";
    }
}
