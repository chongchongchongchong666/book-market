package com.bookmarket.web;

import com.bookmarket.entity.User;
import com.bookmarket.interceptor.LoginInterceptor;
import com.bookmarket.mapper.UserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 流水管理模块权限与分页接口集成测试
 *
 * <p>验证：订单明细/统计数据仅流水管理员（FINANCE）可访问与导出，
 * 普通管理员/普通用户一律 403；商家商品列表分页接口结构正确。</p>
 *
 * @author book-market
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("流水管理权限与分页接口测试")
class FinanceApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserMapper userMapper;

    /** 流水管理员会话 */
    private MockHttpSession financeSession;

    /** 普通用户会话 */
    private MockHttpSession userSession;

    /** 普通管理员会话 */
    private MockHttpSession adminSession;

    /**
     * 准备三类角色会话
     */
    @BeforeEach
    void setUp() {
        financeSession = sessionWith(createUser("fin_api", "FINANCE"));
        userSession = sessionWith(createUser("usr_api", "USER"));
        adminSession = sessionWith(createUser("adm_api", "ADMIN"));
    }

    /**
     * 未登录访问流水统计返回 401
     */
    @Test
    @DisplayName("权限：未登录访问流水统计 401")
    void testRequireLogin() throws Exception {
        mockMvc.perform(get("/finance/api/daily")
                        .param("start", "2026-12-01").param("end", "2026-12-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(401));
    }

    /**
     * 普通用户与普通管理员访问流水统计/订单明细导出均 403（敏感数据隔离）
     */
    @Test
    @DisplayName("权限：普通用户/普通管理员无权访问敏感数据 403")
    void testForbiddenForNonFinance() throws Exception {
        // 普通用户：统计 403 / 明细导出 403
        mockMvc.perform(get("/finance/api/daily")
                        .param("start", "2026-12-01").param("end", "2026-12-31").session(userSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403));
        mockMvc.perform(get("/finance/api/export")
                        .param("start", "2026-12-01").param("end", "2026-12-31").session(userSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403));
        // 普通管理员同样无权（仅流水管理员专属）
        mockMvc.perform(get("/finance/api/daily")
                        .param("start", "2026-12-01").param("end", "2026-12-31").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403));
        mockMvc.perform(get("/finance/api/rank")
                        .param("start", "2026-12-01").param("end", "2026-12-31").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403));
    }

    /**
     * 流水管理员可正常访问统计与退货流水
     */
    @Test
    @DisplayName("权限：流水管理员正常访问统计接口 200")
    void testFinanceAllowed() throws Exception {
        mockMvc.perform(get("/finance/api/daily")
                        .param("start", "2026-12-01").param("end", "2026-12-31").session(financeSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
        mockMvc.perform(get("/finance/api/returns").session(financeSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
    }

    /**
     * 商品分页接口：分页结构完整（total/page/pageSize/list）
     */
    @Test
    @DisplayName("分页：商品分页接口结构正确")
    void testGoodsPageApi() throws Exception {
        mockMvc.perform(get("/merchant/goods/api/page")
                        .param("page", "1").param("pageSize", "5").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.pageSize").value(5))
                .andExpect(jsonPath("$.data.total").isNumber())
                .andExpect(jsonPath("$.data.list").isArray());
    }

    /* ==================== 测试辅助方法 ==================== */

    /**
     * 创建测试用户
     */
    private User createUser(String username, String role) {
        User user = new User();
        user.setUsername(username + "_" + java.util.UUID.randomUUID().toString().substring(0, 8));
        user.setPassword("$2a$10$testtesttesttesttesttest");
        user.setNickname("接口测试用户");
        user.setRole(role);
        user.setStatus(1);
        userMapper.insert(user);
        return user;
    }

    /**
     * 构造携带登录用户的会话
     */
    private MockHttpSession sessionWith(User user) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(LoginInterceptor.SESSION_USER_KEY, user);
        return session;
    }
}
