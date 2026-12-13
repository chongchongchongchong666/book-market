package com.bookmarket.config;

import com.bookmarket.entity.User;
import com.bookmarket.interceptor.LoginInterceptor;
import com.bookmarket.service.CartService;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * 全局模型增强器
 *
 * <p>为所有页面视图统一注入 cartCount（导航购物车角标数量），
 * 避免每个 Controller 重复准备公共模型数据。</p>
 *
 * @author book-market
 */
@ControllerAdvice
@RequiredArgsConstructor
public class GlobalModelAdvice {

    /** 购物车业务层 */
    private final CartService cartService;

    /**
     * 公共模型属性：当前用户购物车数量（未登录为 0）
     *
     * @param session 会话对象
     * @return 购物车记录数
     */
    @ModelAttribute("cartCount")
    public long cartCount(HttpSession session) {
        User user = (User) session.getAttribute(LoginInterceptor.SESSION_USER_KEY);
        return user == null ? 0L : cartService.count(user.getId());
    }
}
