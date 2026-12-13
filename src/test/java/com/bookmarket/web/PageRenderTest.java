package com.bookmarket.web;

import com.bookmarket.dto.GoodsForm;
import com.bookmarket.dto.RegisterForm;
import com.bookmarket.entity.User;
import com.bookmarket.interceptor.LoginInterceptor;
import com.bookmarket.service.GoodsService;
import com.bookmarket.service.UserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * 页面渲染与请求链路集成测试（MockMvc）
 *
 * <p>验证真实前端页面（Thymeleaf）渲染、登录拦截器鉴权、
 * 接口统一响应格式——保证「浏览器端全流程可操作」的交付质量。</p>
 *
 * @author book-market
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("页面渲染与链路集成测试")
class PageRenderTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserService userService;

    @Autowired
    private GoodsService goodsService;

    /**
     * 首页渲染：包含热销推荐区块
     */
    @Test
    @DisplayName("页面：首页正常渲染")
    void testHomePage() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("热销推荐")))
                .andExpect(content().string(containsString("最新上架")));
    }

    /**
     * 商品检索页渲染：包含成色筛选与价格区间控件
     */
    @Test
    @DisplayName("页面：商品检索页正常渲染")
    void testGoodsListPage() throws Exception {
        mockMvc.perform(get("/goods/list"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("成色")))
                .andExpect(content().string(containsString("价格")));
    }

    /**
     * 商品详情页渲染：展示书名与加入购物车按钮
     */
    @Test
    @DisplayName("页面：商品详情页正常渲染")
    void testGoodsDetailPage() throws Exception {
        Long goodsId = createGoods("集成测试用书");
        mockMvc.perform(get("/goods/" + goodsId))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("集成测试用书")))
                .andExpect(content().string(containsString("加入购物车")));
    }

    /**
     * 登录/注册页渲染
     */
    @Test
    @DisplayName("页面：登录注册页正常渲染")
    void testLoginRegisterPage() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("欢迎回来")));
        mockMvc.perform(get("/register"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("创建账号")));
    }

    /**
     * 登录拦截器：未登录访问购物车被重定向到登录页（携带提示参数）
     */
    @Test
    @DisplayName("拦截器：未登录访问购物车重定向登录页")
    void testCartRequireLogin() throws Exception {
        mockMvc.perform(get("/cart"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/login?msg=*"));
    }

    /**
     * 登录拦截器：未登录访问商家后台被重定向到登录页
     */
    @Test
    @DisplayName("拦截器：未登录访问商家后台被拦截")
    void testMerchantRequireLogin() throws Exception {
        mockMvc.perform(get("/merchant"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/login?msg=*"));
    }

    /**
     * 角色鉴权：普通用户访问商家后台被拦截（重定向首页并携带无权限提示）
     */
    @Test
    @DisplayName("拦截器：普通用户无权访问商家后台")
    void testMerchantRoleCheck() throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(LoginInterceptor.SESSION_USER_KEY, buildUser("USER"));

        mockMvc.perform(get("/merchant").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/?msg=*"));
    }

    /**
     * 登录接口：账号密码正确返回 200 与用户信息（含登录态写入）
     */
    @Test
    @DisplayName("接口：登录成功返回统一响应格式")
    void testLoginApi() throws Exception {
        // 注册一个新用户
        RegisterForm form = new RegisterForm();
        form.setUsername("api_user_" + System.nanoTime() % 100000);
        form.setPassword("123456");
        form.setNickname("接口测试用户");
        User user = userService.register(form);
        assertNotNull(user);

        mockMvc.perform(post("/auth/login")
                        .contentType("application/json")
                        .content("{\"username\":\"" + form.getUsername() + "\",\"password\":\"123456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.username").value(form.getUsername()));
    }

    /**
     * 登录接口：密码错误返回业务错误提示
     */
    @Test
    @DisplayName("接口：密码错误返回友好错误提示")
    void testLoginApiWrongPassword() throws Exception {
        mockMvc.perform(post("/auth/login")
                        .contentType("application/json")
                        .content("{\"username\":\"not_exist_user_x\",\"password\":\"bad\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    /**
     * 商品入库接口：参数校验失败返回 400 与字段提示
     */
    @Test
    @DisplayName("接口：商品入库参数校验失败返回字段提示")
    void testSaveGoodsValidation() throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(LoginInterceptor.SESSION_USER_KEY, buildUser("MERCHANT"));

        mockMvc.perform(post("/merchant/goods/save").session(session)
                        .contentType("application/json")
                        .content("{\"name\":\"\",\"author\":\"a\",\"publisher\":\"p\",\"price\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    /* ==================== 测试辅助方法 ==================== */

    /**
     * 构建指定角色的测试用户实体（仅用于 Session 模拟）
     */
    /**
     * 页面：流水数据看板正常渲染（FINANCE 专属，覆盖渲染盲区）
     */
    @Test
    @DisplayName("页面：流水数据看板正常渲染")
    void testFinancePage() throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(LoginInterceptor.SESSION_USER_KEY, buildUser("FINANCE"));
        mockMvc.perform(get("/finance").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("流水数据看板")))
                .andExpect(content().string(containsString("平台运营雷达图")))
                .andExpect(content().string(containsString("用户购买明细")));
    }

    /**
     * 页面：PDF 导入向导页正常渲染（覆盖渲染盲区）
     */
    @Test
    @DisplayName("页面：PDF 导入向导页正常渲染")
    void testImportPage() throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(LoginInterceptor.SESSION_USER_KEY, buildUser("MERCHANT"));
        mockMvc.perform(get("/merchant/import").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("PDF 导入自动上架")))
                .andExpect(content().string(containsString("上传 PDF")));
    }

    private User buildUser(String role) {
        User user = new User();
        user.setId(System.nanoTime() % 100000);
        user.setUsername("mock_" + role.toLowerCase());
        user.setNickname("模拟用户");
        user.setRole(role);
        user.setStatus(1);
        return user;
    }

    /**
     * 创建一件测试商品并返回ID（详情页渲染用）
     */
    private Long createGoods(String name) {
        User merchant = buildUser("MERCHANT");
        GoodsForm form = new GoodsForm();
        form.setName(name);
        form.setAuthor("测试作者");
        form.setPublisher("测试出版社");
        form.setPrice(new BigDecimal("9.90"));
        form.setConditionGrade("NEW");
        form.setConditionDesc("全新测试用书");
        form.setCoverImage("/img/covers/cover1.svg");
        form.setCategoryId(1L);
        form.setStock(3);
        form.setStatus(1);
        // 归属校验需要真实存在无外键约束，直接入库即可
        return goodsService.create(form, merchant);
    }
}
