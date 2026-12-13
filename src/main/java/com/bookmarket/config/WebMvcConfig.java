package com.bookmarket.config;

import com.bookmarket.interceptor.LoginInterceptor;
import com.bookmarket.interceptor.RateLimitInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web MVC 配置类
 *
 * <p>职责：</p>
 * <ul>
 *   <li>注册登录拦截器，配置拦截/放行路径（依赖注入 LoginInterceptor）；</li>
 *   <li>注册限流拦截器，对登录/注册等敏感接口防暴力破解（依赖注入 RateLimitInterceptor）；</li>
 *   <li>配置静态资源与上传图片目录的映射，保证封面图片可访问。</li>
 * </ul>
 *
 * @author book-market
 */
@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    /** 登录拦截器（构造器注入，Spring IoC 管理） */
    private final LoginInterceptor loginInterceptor;

    /** 接口限流拦截器（构造器注入，敏感接口防刷） */
    private final RateLimitInterceptor rateLimitInterceptor;

    /** 上传目录（已由启动类锚定为绝对路径，任何工作目录启动均可解析） */
    @org.springframework.beans.factory.annotation.Value("${book.upload-dir:./uploads}")
    private String uploadDir;

    /**
     * 注册拦截器并配置路径规则
     *
     * @param registry 拦截器注册器
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(loginInterceptor)
                // 拦截需要登录的业务路径（/finance/** 为流水管理员专属，拦截器内做角色鉴权）
                // /pay 与 /api/pay/** 为支付链路，必须登录（防 0 元下单越权）
                // /user/** 个人用户端（个人中心/地址/收藏/历史/消息/反馈）
                .addPathPatterns("/cart/**", "/order/**", "/merchant/**", "/finance/**",
                        "/user/**", "/manage/**", "/pay", "/api/pay/**", "/api/return/**")
                // 放行静态资源与登录注册页
                .excludePathPatterns("/", "/login", "/register", "/goods/**",
                        "/css/**", "/js/**", "/img/**", "/error", "/error-page");
        // 限流拦截器：覆盖登录注册（防暴力破解）、下单/支付确认（防重复提交）与公开写接口
        registry.addInterceptor(rateLimitInterceptor)
                .addPathPatterns("/auth/login", "/auth/register", "/order/submit",
                        "/api/pay/confirm", "/api/pay/notify", "/api/ai/**",
                        "/review/add", "/review/api/**");
    }

    /**
     * 配置上传图片的静态资源映射：/uploads/** -> 上传目录（绝对路径锚定，尾部斜杠保证目录语义）
     * 上传文件名含时间戳/唯一标识，按 7 天长缓存减少重复传输
     *
     * @param registry 资源处理器注册器
     */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // 让浏览器可通过 /uploads/xxx.jpg 访问上传的封面图片
        String location = java.nio.file.Path.of(uploadDir).toUri().toString();
        if (!location.endsWith("/")) {
            location += "/";
        }
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations(location)
                .setCachePeriod(7 * 24 * 3600);
    }
}
