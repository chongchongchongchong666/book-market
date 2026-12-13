package com.bookmarket.service;

import com.bookmarket.dto.GoodsForm;
import com.bookmarket.dto.ReviewForm;
import com.bookmarket.entity.BookReview;
import com.bookmarket.entity.User;
import com.bookmarket.exception.BizException;
import com.bookmarket.mapper.UserMapper;
import com.bookmarket.util.PageResult;
import com.bookmarket.vo.ReviewStatsVO;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 书评模块单元测试（拓展功能：书评与评分）
 *
 * <p>覆盖场景：发表书评、防重复评价、字段校验规则、分页查询、
 * 评分统计（平均分/总数）、评价状态查询、不存在商品报错。</p>
 *
 * @author book-market
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("书评模块测试（拓展功能）")
class ReviewServiceTest {

    @Autowired
    private ReviewService reviewService;

    @Autowired
    private GoodsService goodsService;

    @Autowired
    private UserMapper userMapper;

    /** 测试用户 */
    private User userA;

    /** 另一测试用户（评分统计用） */
    private User userB;

    /** 测试商品ID */
    private Long goodsId;

    /** 参数校验器 */
    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    /**
     * 每个测试前准备：两个用户 + 一件商品
     */
    @BeforeEach
    void setUp() {
        userA = createUser("review_a");
        userB = createUser("review_b");
        goodsId = createGoods("书评测试用书");
    }

    /**
     * 发表书评成功：字段完整落库
     */
    @Test
    @DisplayName("发表：书评成功落库")
    void testAddReview() {
        Long reviewId = reviewService.add(buildForm(5, "书很新，内容精彩，值得购买"), userA);

        assertNotNull(reviewId, "发表后应返回书评ID");
        PageResult<BookReview> page = reviewService.pageByGoods(goodsId, 1, 10);
        assertEquals(1, page.getTotal());
        BookReview saved = page.getList().get(0);
        assertEquals(5, saved.getRating());
        assertEquals("书很新，内容精彩，值得购买", saved.getContent());
        assertEquals(userA.getId(), saved.getUserId());
        assertNotNull(saved.getNickname(), "应保存评价人昵称快照");
    }

    /**
     * 防重复评价：同一用户对同一商品仅可评价一次
     */
    @Test
    @DisplayName("防重复：同一用户不可重复评价同一本书")
    void testDuplicateReviewBlocked() {
        reviewService.add(buildForm(5, "第一次评价内容"), userA);

        BizException ex = assertThrows(BizException.class,
                () -> reviewService.add(buildForm(4, "第二次评价内容"), userA));
        assertEquals(400, ex.getCode());
        assertEquals(1, reviewService.stats(goodsId).getCount(), "重复评价不应落库");
    }

    /**
     * 不同用户可评价同一本书
     */
    @Test
    @DisplayName("多用户：不同用户可分别评价同一本书")
    void testMultiUserReview() {
        reviewService.add(buildForm(5, "用户A的评价内容"), userA);
        reviewService.add(buildForm(3, "用户B的评价内容"), userB);

        assertEquals(2, reviewService.stats(goodsId).getCount());
    }

    /**
     * 评分统计：平均分与总数正确（4 星 + 5 星 -> 4.5 / 2 条）
     */
    @Test
    @DisplayName("统计：平均分与总数正确")
    void testReviewStats() {
        // 空评价时统计为 0
        ReviewStatsVO empty = reviewService.stats(goodsId);
        assertEquals(0.0, empty.getAvgRating());
        assertEquals(0L, empty.getCount());

        reviewService.add(buildForm(4, "四星评价测试内容"), userA);
        reviewService.add(buildForm(5, "五星评价测试内容"), userB);

        ReviewStatsVO stats = reviewService.stats(goodsId);
        assertEquals(2, stats.getCount());
        assertEquals(4.5, stats.getAvgRating(), 0.01, "平均分应为 (4+5)/2=4.5");
    }

    /**
     * 字段校验（@Valid 注解）：评分越界/内容过短/内容为空均校验失败
     */
    @Test
    @DisplayName("字段校验：书评表单校验规则生效")
    void testReviewFormValidation() {
        // 评分 0 星 -> 失败
        ReviewForm form = buildForm(0, "合法的评价内容长度");
        assertFalse(validator.validate(form).isEmpty(), "评分 0 星应校验失败");

        // 评分 6 星 -> 失败
        form = buildForm(6, "合法的评价内容长度");
        assertFalse(validator.validate(form).isEmpty(), "评分 6 星应校验失败");

        // 内容过短 -> 失败
        form = buildForm(5, "好");
        assertFalse(validator.validate(form).isEmpty(), "内容过短应校验失败");

        // 内容为空 -> 失败
        form = buildForm(5, "  ");
        assertFalse(validator.validate(form).isEmpty(), "内容为空应校验失败");

        // 合法表单 -> 通过
        form = buildForm(5, "书很新，内容精彩，值得购买");
        assertTrue(validator.validate(form).isEmpty(), "合法表单应通过校验");
    }

    /**
     * 分页查询：按发布时间倒序，分页数量正确
     */
    @Test
    @DisplayName("分页：书评分页查询正确")
    void testReviewPagination() {
        for (int i = 1; i <= 5; i++) {
            User u = createUser("review_p" + i);
            reviewService.add(buildForm(5, "第 " + i + " 条分页测试评价"), u);
        }
        PageResult<BookReview> page1 = reviewService.pageByGoods(goodsId, 1, 2);
        assertEquals(5, page1.getTotal());
        assertEquals(2, page1.getList().size(), "每页应为 2 条");
        assertEquals(3, page1.getTotalPages());

        PageResult<BookReview> page2 = reviewService.pageByGoods(goodsId, 2, 2);
        assertEquals(2, page2.getList().size());
        assertNotEquals(page1.getList().get(0).getId(), page2.getList().get(0).getId(),
                "不同页数据不应重复");
    }

    /**
     * 评价状态查询：未评价 false，已评价 true
     */
    @Test
    @DisplayName("状态：评价状态查询正确")
    void testHasReviewed() {
        assertFalse(reviewService.hasReviewed(goodsId, userA.getId()), "未评价应返回 false");
        reviewService.add(buildForm(5, "状态查询测试评价"), userA);
        assertTrue(reviewService.hasReviewed(goodsId, userA.getId()), "已评价应返回 true");
        assertFalse(reviewService.hasReviewed(goodsId, userB.getId()), "其他用户不受影响");
    }

    /**
     * 不存在的商品：发表书评报 404
     */
    @Test
    @DisplayName("异常：对不存在的商品评价报错")
    void testReviewOnMissingGoods() {
        ReviewForm form = buildForm(5, "这条评价不会成功落库");
        form.setGoodsId(999999L);
        BizException ex = assertThrows(BizException.class, () -> reviewService.add(form, userA));
        assertEquals(404, ex.getCode());
    }

    /* ==================== 测试辅助方法 ==================== */

    /**
     * 构建书评表单
     */
    private ReviewForm buildForm(int rating, String content) {
        ReviewForm form = new ReviewForm();
        form.setGoodsId(goodsId);
        form.setRating(rating);
        form.setContent(content);
        return form;
    }

    /**
     * 创建测试用户（账号附加时间戳避免冲突）
     */
    private User createUser(String username) {
        User user = new User();
        // 时间戳取低位随机后缀，保证账号总长不超过 username 字段上限（30 字符）
        user.setUsername(username + "_" + java.util.UUID.randomUUID().toString().substring(0, 8));
        user.setPassword("$2a$10$testtesttesttesttesttest");
        user.setNickname("书评测试用户");
        user.setRole("USER");
        user.setStatus(1);
        userMapper.insert(user);
        return user;
    }

    /**
     * 创建测试商品
     */
    private Long createGoods(String name) {
        User merchant = createUser("review_merchant");
        merchant.setRole("MERCHANT");

        GoodsForm form = new GoodsForm();
        form.setName(name);
        form.setAuthor("测试作者");
        form.setPublisher("测试出版社");
        form.setPrice(new BigDecimal("12.50"));
        form.setConditionGrade("GOOD");
        form.setConditionDesc("八成新测试用书");
        form.setCoverImage("/img/covers/cover1.svg");
        form.setCategoryId(1L);
        form.setStock(5);
        form.setStatus(1);
        return goodsService.create(form, merchant);
    }
}
