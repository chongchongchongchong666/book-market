package com.bookmarket.web;

import com.bookmarket.dto.RegisterForm;
import com.bookmarket.entity.User;
import com.bookmarket.interceptor.LoginInterceptor;
import com.bookmarket.service.GoodsService;
import com.bookmarket.dto.GoodsForm;
import com.bookmarket.service.UserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 书评接口集成测试（拓展功能）
 *
 * <p>验证：未登录发表被拦截、登录后发表成功、防重复提示、公开查询接口。</p>
 *
 * @author book-market
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("书评接口测试（拓展功能）")
class ReviewApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserService userService;

    @Autowired
    private GoodsService goodsService;

    /**
     * 未登录发表书评返回 401
     */
    @Test
    @DisplayName("接口：未登录发表书评返回 401")
    void testAddReviewRequireLogin() throws Exception {
        mockMvc.perform(post("/review/add")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"goodsId\":1,\"rating\":5,\"content\":\"这是一条测试评价内容\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(401));
    }

    /**
     * 登录后发表成功 -> 统计 +1 -> 重复发表被拒
     */
    @Test
    @DisplayName("接口：发表成功与防重复完整链路")
    void testAddAndDuplicate() throws Exception {
        Long goodsId = createGoods();
        MockHttpSession session = loginSession();

        // 1. 发表成功
        mockMvc.perform(post("/review/add").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"goodsId\":" + goodsId + ",\"rating\":5,\"content\":\"接口测试评价，书品相很好\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.reviewId").isNumber());

        // 2. 评分统计 +1
        mockMvc.perform(get("/review/api/stats?goodsId=" + goodsId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.count").value(1))
                .andExpect(jsonPath("$.data.avgRating").value(5.0));

        // 3. 重复发表被拒（每本书每人限评一次）
        mockMvc.perform(post("/review/add").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"goodsId\":" + goodsId + ",\"rating\":4,\"content\":\"这是重复的评价内容\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));

        // 4. 书评列表公开可查
        mockMvc.perform(get("/review/api/list?goodsId=" + goodsId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(1));
    }

    /**
     * 参数校验：评分越界返回 400 字段提示
     */
    @Test
    @DisplayName("接口：评分越界返回校验错误提示")
    void testValidation() throws Exception {
        Long goodsId = createGoods();
        MockHttpSession session = loginSession();

        mockMvc.perform(post("/review/add").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"goodsId\":" + goodsId + ",\"rating\":9,\"content\":\"评分越界的评价内容\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    /* ==================== 测试辅助方法 ==================== */

    /**
     * 创建登录会话（注册新用户并模拟登录态）
     */
    private MockHttpSession loginSession() {
        RegisterForm form = new RegisterForm();
        form.setUsername("api_rv_" + System.nanoTime() % 10000000);
        form.setPassword("123456");
        form.setNickname("接口书评用户");
        User user = userService.register(form);
        // 注册返回的用户密码为空，补全登录态所需字段
        user.setRole("USER");
        user.setStatus(1);

        MockHttpSession session = new MockHttpSession();
        session.setAttribute(LoginInterceptor.SESSION_USER_KEY, user);
        return session;
    }

    /**
     * 创建测试商品
     */
    private Long createGoods() {
        MockHttpSession session = loginSession();
        User merchant = (User) session.getAttribute(LoginInterceptor.SESSION_USER_KEY);
        merchant.setRole("MERCHANT");

        GoodsForm form = new GoodsForm();
        form.setName("接口书评测试书");
        form.setAuthor("测试作者");
        form.setPublisher("测试出版社");
        form.setPrice(new BigDecimal("9.90"));
        form.setConditionGrade("NEW");
        form.setConditionDesc("全新接口测试用书");
        form.setCoverImage("/img/covers/cover1.svg");
        form.setCategoryId(1L);
        form.setStock(3);
        form.setStatus(1);
        return goodsService.create(form, merchant);
    }
}
