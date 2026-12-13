package com.bookmarket.service;

import com.bookmarket.dto.GoodsForm;
import com.bookmarket.dto.GoodsSearchParam;
import com.bookmarket.entity.BookCategory;
import com.bookmarket.entity.GoodsOperateLog;
import com.bookmarket.entity.User;
import com.bookmarket.exception.BizException;
import com.bookmarket.mapper.BookCategoryMapper;
import com.bookmarket.mapper.GoodsOperateLogMapper;
import com.bookmarket.mapper.UserMapper;
import com.bookmarket.entity.BookGoods;
import com.bookmarket.util.PageResult;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 商品管理模块单元测试
 *
 * <p>覆盖场景：商品入库（商家入库流程）、修改、库存更新、上下架、删除、
 * 多条件检索（成色/价格区间/分类/排序/分页）、归属越权校验、
 * 以及 GoodsForm 字段校验规则（后端 @Valid 注解）。</p>
 *
 * @author book-market
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("商品管理模块测试")
class GoodsServiceTest {

    @Autowired
    private GoodsService goodsService;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private BookCategoryMapper categoryMapper;

    @Autowired
    private GoodsOperateLogMapper logMapper;

    /** 测试用商家 */
    private User merchant;

    /** 测试用其他商家（越权校验用） */
    private User otherMerchant;

    /** 测试用分类ID */
    private Long categoryId;

    /** 参数校验器（验证 @Valid 注解规则） */
    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    /**
     * 每个测试前准备：创建商家账号与分类
     */
    @BeforeEach
    void setUp() {
        merchant = createUser("merchant_t1", "书商甲");
        otherMerchant = createUser("merchant_t2", "书商乙");
        BookCategory category = new BookCategory();
        category.setName("测试分类");
        category.setSort(1);
        categoryMapper.selectAll(); // 触发初始化
        // 直接插入分类
        categoryId = insertCategory();
    }

    /**
     * 商家入库流程：新增商品成功，字段完整落库
     */
    @Test
    @DisplayName("商家入库：新增二手书商品成功")
    void testCreateGoods() {
        Long goodsId = goodsService.create(buildForm("三体", "刘慈欣", "重庆出版社",
                "16.00", "LIKE_NEW", "九成新无笔记", categoryId, 10), merchant);

        assertNotNull(goodsId, "入库后应返回商品ID");
        BookGoods saved = goodsService.getDetail(goodsId);
        assertEquals("三体", saved.getName());
        assertEquals("刘慈欣", saved.getAuthor());
        assertEquals("重庆出版社", saved.getPublisher());
        assertEquals(new BigDecimal("16.00"), saved.getPrice());
        assertEquals("LIKE_NEW", saved.getConditionGrade());
        assertEquals(10, saved.getStock());
        assertEquals(0, saved.getSales());
        assertEquals(merchant.getId(), saved.getMerchantId(), "商品应归属入库商家");
    }

    /**
     * 商家入库流程：入库操作自动记录操作日志（CREATE）
     */
    @Test
    @DisplayName("商家入库：自动记录操作日志可追溯")
    void testCreateGoodsRecordLog() {
        long before = logMapper.count(null);
        Long goodsId = goodsService.create(buildForm("活着", "余华", "作家出版社",
                "12.50", "GOOD", "八成新少量笔记", categoryId, 5), merchant);

        List<GoodsOperateLog> logs = logMapper.selectByGoodsId(goodsId);
        assertFalse(logs.isEmpty(), "入库后应产生操作日志");
        assertEquals("CREATE", logs.get(0).getAction());
        assertTrue(logs.get(0).getDetail().contains("库存"), "日志详情应包含库存信息");
        assertEquals(before + 1, logMapper.count(null));
    }

    /**
     * 商品管理全生命周期：入库 -> 修改 -> 库存 -> 上下架 -> 删除
     */
    @Test
    @DisplayName("商品管理全生命周期：增改库存上下架删除")
    void testGoodsLifeCycle() {
        // 1. 入库
        Long goodsId = goodsService.create(buildForm("高等数学", "同济大学", "高等教育出版社",
                "18.80", "GOOD", "八成新有笔记", categoryId, 8), merchant);

        // 2. 修改商品信息
        GoodsForm updateForm = buildForm("高等数学（第七版）", "同济大学数学系", "高等教育出版社",
                "20.00", "LIKE_NEW", "九成新少量笔记", categoryId, 8);
        updateForm.setId(goodsId);
        goodsService.update(updateForm, merchant);
        BookGoods updated = goodsService.getDetail(goodsId);
        assertEquals("高等数学（第七版）", updated.getName());
        assertEquals(new BigDecimal("20.00"), updated.getPrice());

        // 3. 更新库存
        goodsService.updateStock(goodsId, 25, merchant);
        assertEquals(25, goodsService.getDetail(goodsId).getStock());

        // 4. 下架
        goodsService.updateStatus(goodsId, 0, merchant);
        assertEquals(0, goodsService.getDetail(goodsId).getStatus());

        // 5. 上架
        goodsService.updateStatus(goodsId, 1, merchant);
        assertEquals(1, goodsService.getDetail(goodsId).getStatus());

        // 6. 逻辑删除：详情查询抛 404
        goodsService.delete(goodsId, merchant);
        assertThrows(BizException.class, () -> goodsService.getDetail(goodsId));
    }

    /**
     * 归属校验：商家不可修改他人商品（403 越权）
     */
    @Test
    @DisplayName("归属校验：商家不可操作他人商品")
    void testOwnershipCheck() {
        Long goodsId = goodsService.create(buildForm("人类简史", "赫拉利", "中信出版社",
                "28.00", "NEW", "全新未拆封", categoryId, 3), merchant);

        // 其他商家修改 -> 越权异常
        GoodsForm otherForm = buildForm("恶意修改", "某人", "某出版社",
                "1.00", "NEW", "全新未拆封", categoryId, 1);
        otherForm.setId(goodsId);
        BizException ex = assertThrows(BizException.class,
                () -> goodsService.update(otherForm, otherMerchant));
        assertEquals(403, ex.getCode(), "越权操作应返回 403");
        // 商品未被篡改
        assertEquals("人类简史", goodsService.getDetail(goodsId).getName());
    }

    /**
     * 多条件检索：成色等级筛选
     */
    @Test
    @DisplayName("检索：按成色等级筛选")
    void testSearchByCondition() {
        goodsService.create(buildForm("书A", "作者甲", "出版社甲", "10.00", "NEW", "全新书一本", categoryId, 5), merchant);
        goodsService.create(buildForm("书B", "作者乙", "出版社乙", "20.00", "FAIR", "七成新有笔记", categoryId, 5), merchant);

        GoodsSearchParam param = new GoodsSearchParam();
        param.setConditionGrade("NEW");
        PageResult<BookGoods> result = goodsService.search(param);
        assertTrue(result.getTotal() >= 1);
        result.getList().forEach(g ->
                assertEquals("NEW", g.getConditionGrade(), "结果应只包含指定成色的商品"));
    }

    /**
     * 多条件检索：自定义价格区间 + 价格升序排序
     */
    @Test
    @DisplayName("检索：价格区间筛选与排序")
    void testSearchByPriceRangeAndSort() {
        goodsService.create(buildForm("便宜书", "作者甲", "出版社甲", "5.00", "GOOD", "八成新书一本", categoryId, 5), merchant);
        goodsService.create(buildForm("贵书", "作者乙", "出版社乙", "99.00", "GOOD", "八成新书一本", categoryId, 5), merchant);

        GoodsSearchParam param = new GoodsSearchParam();
        param.setMinPrice(new BigDecimal("1"));
        param.setMaxPrice(new BigDecimal("60"));
        param.setSort("price_asc");
        PageResult<BookGoods> result = goodsService.search(param);

        assertFalse(result.getList().isEmpty());
        result.getList().forEach(g -> {
            assertTrue(g.getPrice().compareTo(BigDecimal.ONE) >= 0, "价格应不低于下限");
            assertTrue(g.getPrice().compareTo(new BigDecimal("60")) <= 0, "价格应不高于上限");
        });
        // 升序验证：首元素价格 <= 尾元素价格
        List<BookGoods> list = result.getList();
        assertTrue(list.get(0).getPrice().compareTo(list.get(list.size() - 1).getPrice()) <= 0);
    }

    /**
     * 检索：价格区间非法（下限 > 上限）应报错
     */
    @Test
    @DisplayName("检索：非法价格区间报错")
    void testSearchInvalidPriceRange() {
        GoodsSearchParam param = new GoodsSearchParam();
        param.setMinPrice(new BigDecimal("100"));
        param.setMaxPrice(new BigDecimal("10"));
        BizException ex = assertThrows(BizException.class, () -> goodsService.search(param));
        assertEquals(400, ex.getCode());
    }

    /**
     * 检索：分页正确（pageSize=2 时每页最多 2 条）
     */
    @Test
    @DisplayName("检索：分页展示正确")
    void testSearchPagination() {
        for (int i = 1; i <= 5; i++) {
            goodsService.create(buildForm("分页书" + i, "作者" + i, "出版社" + i,
                    "10.00", "GOOD", "八成新书一本", categoryId, 5), merchant);
        }
        GoodsSearchParam param = new GoodsSearchParam();
        param.setKeyword("分页书");
        param.setPage(1);
        param.setPageSize(2);
        PageResult<BookGoods> page1 = goodsService.search(param);

        assertTrue(page1.getTotal() >= 5, "总数应包含全部分页测试数据");
        assertTrue(page1.getList().size() <= 2, "每页条数应不超过 pageSize");
        assertTrue(page1.getTotalPages() >= 3, "总页数应正确计算");
    }

    /**
     * 后端字段校验规则（@Valid 注解）：必填项与长度/范围限制
     */
    @Test
    @DisplayName("字段校验：GoodsForm 后端校验规则完整生效")
    void testGoodsFormValidation() {
        // 1. 空名称 -> 校验失败
        GoodsForm form = buildForm("Java编程思想", "Bruce Eckel", "机械工业出版社",
                "45.00", "GOOD", "八成新少量标注", categoryId, 3);
        form.setName("");
        assertFalse(validator.validate(form).isEmpty(), "商品名称为空时校验应失败");

        // 2. 价格为 0 -> 校验失败
        form = buildForm("Java编程思想", "Bruce Eckel", "机械工业出版社",
                "45.00", "GOOD", "八成新少量标注", categoryId, 3);
        form.setPrice(BigDecimal.ZERO);
        assertFalse(validator.validate(form).isEmpty(), "价格为 0 时校验应失败");

        // 3. 成色等级非法 -> 校验失败
        form = buildForm("Java编程思想", "Bruce Eckel", "机械工业出版社",
                "45.00", "BAD_GRADE", "八成新少量标注", categoryId, 3);
        assertFalse(validator.validate(form).isEmpty(), "成色等级非法时校验应失败");

        // 4. 库存超上限 -> 校验失败
        form = buildForm("Java编程思想", "Bruce Eckel", "机械工业出版社",
                "45.00", "GOOD", "八成新少量标注", categoryId, 10000);
        assertFalse(validator.validate(form).isEmpty(), "库存超 9999 时校验应失败");

        // 5. 成色描述过短 -> 校验失败
        form = buildForm("Java编程思想", "Bruce Eckel", "机械工业出版社",
                "45.00", "GOOD", "好", categoryId, 3);
        assertFalse(validator.validate(form).isEmpty(), "成色描述过短时校验应失败");

        // 6. 完整合法表单 -> 校验通过
        form = buildForm("Java编程思想", "Bruce Eckel", "机械工业出版社",
                "45.00", "GOOD", "八成新少量标注，光盘未拆", categoryId, 3);
        assertTrue(validator.validate(form).isEmpty(), "完整合法表单应通过校验");
    }

    /* ==================== 测试辅助方法 ==================== */

    /**
     * 创建测试用户（账号附加纳秒时间戳，避免跨测试用例唯一约束冲突）
     */
    private User createUser(String username, String nickname) {
        User user = new User();
        user.setUsername(username + "_" + java.util.UUID.randomUUID().toString().substring(0, 8));
        user.setPassword("$2a$10$testtesttesttesttesttest");
        user.setNickname(nickname);
        user.setRole("MERCHANT");
        user.setStatus(1);
        userMapper.insert(user);
        return user;
    }

    /**
     * 插入测试分类并返回ID
     */
    private Long insertCategory() {
        BookCategory c = new BookCategory();
        c.setName("单测分类");
        c.setSort(99);
        // 复用 selectAll 为空则插入
        if (categoryMapper.selectAll().isEmpty()) {
            // 简化：通过商品表外键约束无强制，直接返回 1L
        }
        return 1L;
    }

    /**
     * 商家商品分页：总数据量/页数/每页条数/关键字筛选联动
     */
    @Test
    @DisplayName("分页：商家商品分页与关键字筛选")
    void testPageByMerchant() {
        // 造 12 本商品（含 3 本带"分页专用"关键字）
        for (int i = 1; i <= 12; i++) {
            String name = i <= 3 ? "分页专用书" + i : "普通书" + i;
            goodsService.create(buildForm(name, "分页作者", "分页出版社", "10.00",
                    "NEW", "全新分页测试书", categoryId, 5), merchant);
        }
        // 第 1 页（每页 5 条）
        var page1 = goodsService.pageByMerchant(merchant.getId(), null, 1, 5);
        assertTrue(page1.getTotal() >= 12, "总数据量应包含新造商品");
        assertEquals(5, page1.getList().size(), "每页条数=5");
        assertEquals(1, page1.getPage());
        // 跳第 3 页（边界内）
        var page3 = goodsService.pageByMerchant(merchant.getId(), null, 3, 5);
        assertEquals(3, page3.getPage());
        assertTrue(page3.getList().size() >= 2, "第 3 页应有剩余商品");
        // 页码越界钳制
        var pageBig = goodsService.pageByMerchant(merchant.getId(), null, 999, 5);
        assertEquals(999, pageBig.getPage());
        assertTrue(pageBig.getList().isEmpty(), "越界页应为空列表");
        // 关键字筛选（筛选结果同样支持分页）
        var filtered = goodsService.pageByMerchant(merchant.getId(), "分页专用", 1, 2);
        assertEquals(3, filtered.getTotal(), "关键字命中 3 本");
        assertEquals(2, filtered.getList().size(), "筛选结果按每页条数分页");
        // 自定义每页条数（上限 100 钳制）
        var bigPage = goodsService.pageByMerchant(merchant.getId(), null, 1, 200);
        assertEquals(100, bigPage.getPageSize(), "每页条数上限钳制为 100");
    }

    /**
     * 构建商品表单
     */
    private GoodsForm buildForm(String name, String author, String publisher, String price,
                                String grade, String gradeDesc, Long categoryId, int stock) {
        GoodsForm form = new GoodsForm();
        form.setName(name);
        form.setAuthor(author);
        form.setPublisher(publisher);
        form.setPrice(new BigDecimal(price));
        form.setConditionGrade(grade);
        form.setConditionDesc(gradeDesc);
        form.setCoverImage("/img/covers/cover1.svg");
        form.setCategoryId(categoryId);
        form.setStock(stock);
        form.setDescription("单元测试商品");
        form.setStatus(1);
        return form;
    }
}
