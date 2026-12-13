package com.bookmarket.interceptor;

import com.bookmarket.entity.User;
import com.bookmarket.util.Result;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 登录与权限拦截器
 *
 * <p>职责：</p>
 * <ul>
 *   <li>未登录用户访问受保护路径（购物车/订单/商家后台）时拦截，返回 401；</li>
 *   <li>商家/管理员专属路径做角色校验，越权访问返回 403；</li>
 *   <li>页面请求重定向到登录页，Ajax 请求返回 JSON 统一错误。</li>
 * </ul>
 *
 * @author book-market
 */
@Component
public class LoginInterceptor implements HandlerInterceptor {

    /** 当前登录用户在 Session 中的键名 */
    public static final String SESSION_USER_KEY = "LOGIN_USER";

    /** JSON 序列化工具（用于输出 Ajax 错误响应） */
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 请求预处理：登录校验 + 角色鉴权
     *
     * @param request  请求对象
     * @param response 响应对象
     * @param handler  处理器
     * @return true 放行 / false 已拦截
     */
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        HttpSession session = request.getSession(false);
        User user = session == null ? null : (User) session.getAttribute(SESSION_USER_KEY);

        // ---------- 1. 未登录拦截 ----------
        if (user == null) {
            return deny(request, response, 401, "请先登录", "/login");
        }

        // ---------- 2. 角色鉴权：商家后台仅 MERCHANT / ADMIN 可访问 ----------
        String uri = request.getRequestURI();
        if (uri.startsWith("/merchant") || uri.startsWith("/admin")) {
            if (!"MERCHANT".equals(user.getRole()) && !"ADMIN".equals(user.getRole())) {
                // 已登录但无权限：带回错误提示跳转首页（而非登录页）
                return deny(request, response, 403, "无权限访问商家后台", "/");
            }
        }

        // ---------- 3. 角色鉴权：流水管理模块仅 FINANCE（流水管理员）可访问 ----------
        // 普通管理员（ADMIN）与普通用户均无权限：数据统计 + 退货退款审核为流水管理员专属
        if (uri.startsWith("/finance")) {
            if (!"FINANCE".equals(user.getRole())) {
                return deny(request, response, 403, "无权限访问流水管理模块（仅流水管理员可操作）", "/");
            }
        }

        // ---------- 4. 角色鉴权：反馈处理台三类管理员（ADMIN/MERCHANT/FINANCE）可访问 ----------
        // 普通用户无权查看他人反馈（反馈数据权限隔离：用户仅见本人，管理端全量）
        if (uri.startsWith("/manage")) {
            String role = user.getRole();
            if (!"ADMIN".equals(role) && !"MERCHANT".equals(role) && !"FINANCE".equals(role)) {
                return deny(request, response, 403, "无权限访问反馈处理台（仅管理员可操作）", "/");
            }
        }
        return true;
    }

    /**
     * 统一拒绝访问处理：Ajax 请求返回 JSON，页面请求重定向
     *
     * @param request  请求对象
     * @param response 响应对象
     * @param code     错误码（401/403）
     * @param message  错误提示
     * @param redirect 页面跳转地址
     * @return false（终止后续处理）
     */
    private boolean deny(HttpServletRequest request, HttpServletResponse response,
                         int code, String message, String redirect) throws Exception {
        String xrw = request.getHeader("X-Requested-With");
        if ("XMLHttpRequest".equals(xrw) || isApiRequest(request)) {
            // Ajax / JSON 接口请求：返回统一 JSON 错误
            response.setStatus(200);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write(objectMapper.writeValueAsString(Result.error(code, message)));
        } else {
            // 普通页面请求：重定向并携带错误提示（?msg=），页面自动弹出提示
            String target = redirect + "?msg=" + java.net.URLEncoder.encode(message, "UTF-8");
            response.sendRedirect(target);
        }
        return false;
    }

    /**
     * 判断是否为 JSON 数据接口请求（/api/ 或 /cart/api/ 等路径）
     *
     * @param request 请求对象
     * @return true 是接口请求
     */
    private boolean isApiRequest(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return uri.startsWith("/api/") || uri.contains("/api/") || uri.endsWith("/data")
                || uri.endsWith("/add") || uri.endsWith("/update") || uri.endsWith("/delete")
                || uri.endsWith("/check") || uri.endsWith("/merge") || uri.endsWith("/submit")
                || uri.endsWith("/count");
    }
}
