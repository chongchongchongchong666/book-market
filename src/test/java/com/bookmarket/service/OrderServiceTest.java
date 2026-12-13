package com.bookmarket.service;

import com.bookmarket.dto.GoodsForm;
import com.bookmarket.dto.OrderSubmitForm;
import com.bookmarket.entity.BookGoods;
import com.bookmarket.entity.CartItem;
import com.bookmarket.entity.User;
import com.bookmarket.exception.BizException;
import com.bookmarket.mapper.BookGoodsMapper;
import com.bookmarket.mapper.CartItemMapper;
import com.bookmarket.mapper.OrderInfoMapper;
import com.bookmarket.mapper.UserMapper;
import com.bookmarket.vo.OrderDetailVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;

/**
 * 订单模块单元测试（核心业务规则验证）
 *
 * <p>覆盖场景：购物车批量结算、后端金额计算、下单扣库存（防超卖）、
 * 订单主表+明细落库、库存不足失败回滚（事务一致性）、本人订单数据隔离。</p>
 *
 * @author book-market
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("订单模块测试（防超卖与事务）")
class OrderServiceTest {

    @Autowired
    private OrderService orderService;

    @Autowired
    private CartService cartService;

    @Autowired
    private GoodsService goodsService;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private CartItemMapper cartItemMapper;

    @Autowired
    private OrderInfoMapper orderInfoMapper;

    /** Spy 商品 Mapper：用于模拟扣库存失败验证事务回滚 */
    @SpyBean
    private BookGoodsMapper goodsMapper;

    /** 测试用户 */
    private User user;

    /** 商品A（单价 12.50，库存 5） */
    private Long goodsA;

    /** 商品B（单价 30.00，库存 5） */
    private Long goodsB;

    /**
     * 每个测试前准备：用户 + 两件商品 + 购物车记录
     */
    @BeforeEach
    void setUp() {
        user = createUser("order_user_" + java.util.UUID.randomUUID().toString().substring(0, 8));
        goodsA = createGoods("订单测试书A", "12.50", 5);
        goodsB = createGoods("订单测试书B", "30.00", 5);
        // 加入购物车（默认勾选）
        cartService.add(user.getId(), goodsA, 2);
        cartService.add(user.getId(), goodsB, 1);
    }

    /**
     * 测试后重置 Spy，避免 mock 行为污染其他测试
     */
    @AfterEach
    void resetSpy() {
        Mockito.reset(goodsMapper);
    }

    /**
     * 提交订单：金额由后端计算（12.50×2 + 30.00×1 = 55.00）
     */
    @Test
    @DisplayName("下单：订单金额由后端统一计算")
    void testSubmitAmountCalculatedByBackend() {
        Long orderId = orderService.submit(user.getId(), buildForm(allCartIds()));

        OrderDetailVO detail = orderService.detail(user.getId(), orderId);
        assertEquals(new BigDecimal("55.00"), detail.getOrder().getTotalAmount(),
                "订单总金额应为 12.50×2 + 30.00×1 = 55.00");
        assertEquals("SUBMITTED", detail.getOrder().getStatus());
        assertEquals(2, detail.getItems().size(), "订单明细应有 2 条");
    }

    /**
     * 提交订单：同步扣减库存并累计销量
     */
    @Test
    @DisplayName("下单：扣减库存并累计销量")
    void testSubmitDeductStock() {
        orderService.submit(user.getId(), buildForm(allCartIds()));

        BookGoods a = goodsService.getDetail(goodsA);
        BookGoods b = goodsService.getDetail(goodsB);
        assertEquals(3, a.getStock(), "商品A库存 5-2=3");
        assertEquals(4, b.getStock(), "商品B库存 5-1=4");
        assertEquals(2, a.getSales(), "商品A销量应累计 2");
        assertEquals(1, b.getSales(), "商品B销量应累计 1");
    }

    /**
     * 提交订单：订单明细保存商品快照（名称/成交价）
     */
    @Test
    @DisplayName("下单：订单明细保存商品快照")
    void testSubmitSnapshot() {
        Long orderId = orderService.submit(user.getId(), buildForm(allCartIds()));
        OrderDetailVO detail = orderService.detail(user.getId(), orderId);

        detail.getItems().forEach(it -> {
            assertNotNull(it.getGoodsName(), "明细应包含商品名称快照");
            assertNotNull(it.getPrice(), "明细应包含成交单价快照");
            assertTrue(it.getPrice().compareTo(BigDecimal.ZERO) > 0);
        });
    }

    /**
     * 提交订单：成功后购物车已结算记录被清理
     */
    @Test
    @DisplayName("下单：结算后清理购物车")
    void testSubmitClearCart() {
        orderService.submit(user.getId(), buildForm(allCartIds()));
        assertEquals(0, cartService.listItems(user.getId()).size(), "结算后购物车应清空");
    }

    /**
     * 库存不足：下单失败并抛出业务异常（防超卖）
     *
     * <p>构造方式：购物车有 2 件，商家把库存降到 1 件，下单时校验失败。</p>
     */
    @Test
    @DisplayName("下单：库存不足时拒绝下单")
    void testSubmitStockNotEnough() {
        // 商家将商品A库存降为 1（购物车中该商品数量为 2）
        goodsService.updateStock(goodsA, 1, createMerchantUser());

        BizException ex = assertThrows(BizException.class,
                () -> orderService.submit(user.getId(), buildForm(allCartIds())));
        assertEquals(400, ex.getCode());
        // 库存未被扣减
        assertEquals(1, goodsService.getDetail(goodsA).getStock(), "下单失败后库存应保持不变");
    }

    /**
     * 事务回滚：扣库存失败时整体回滚（第一件已扣库存也应还原）
     *
     * <p>通过 Spy 拦截商品B的扣库存操作返回 0（模拟并发库存不足），
     * 验证商品A已被扣减的库存因事务回滚而还原，且订单不落库。</p>
     */
    @Test
    @DisplayName("下单：扣库存失败触发事务回滚")
    void testSubmitRollbackOnDeductFail() {
        // 模拟商品B扣库存失败（affectedRows=0）
        Mockito.doReturn(0).when(goodsMapper).deductStock(eq(goodsB), anyInt());

        assertThrows(BizException.class,
                () -> orderService.submit(user.getId(), buildForm(allCartIds())));

        // 事务回滚验证：商品A 库存还原为 5（而非 3），销量不变
        assertEquals(5, goodsService.getDetail(goodsA).getStock(),
                "事务回滚后商品A库存应还原");
        assertEquals(0, goodsService.getDetail(goodsA).getSales(),
                "事务回滚后销量应还原");
        // 订单未落库
        assertTrue(orderService.listByUser(user.getId()).isEmpty(),
                "事务回滚后订单不应存在");
        // 购物车未被清理
        assertEquals(2, cartService.listItems(user.getId()).size(),
                "事务回滚后购物车应保留");
    }

    /**
     * 数据隔离：只能查询本人订单（越权返回 404）
     */
    @Test
    @DisplayName("下单：仅本人可查看订单（数据隔离）")
    void testOrderIsolation() {
        Long orderId = orderService.submit(user.getId(), buildForm(allCartIds()));

        User other = createUser("order_other_" + java.util.UUID.randomUUID().toString().substring(0, 8));
        BizException ex = assertThrows(BizException.class,
                () -> orderService.detail(other.getId(), orderId));
        assertEquals(404, ex.getCode(), "查看他人订单应返回 404");
    }

    /**
     * 越权结算：提交他人购物车记录被拒绝
     */
    @Test
    @DisplayName("下单：不可结算他人购物车")
    void testSubmitOthersCart() {
        User other = createUser("order_other2_" + java.util.UUID.randomUUID().toString().substring(0, 8));
        OrderSubmitForm form = buildForm(allCartIds());

        BizException ex = assertThrows(BizException.class,
                () -> orderService.submit(other.getId(), form));
        assertEquals(403, ex.getCode(), "结算他人购物车应返回 403");
    }

    /* ==================== 测试辅助方法 ==================== */

    /**
     * 获取当前用户全部购物车记录ID
     */
    private List<Long> allCartIds() {
        return cartItemMapper.selectByUserId(user.getId()).stream()
                .map(CartItem::getId).toList();
    }

    /**
     * 构建订单提交表单
     */
    private OrderSubmitForm buildForm(List<Long> cartItemIds) {
        OrderSubmitForm form = new OrderSubmitForm();
        form.setCartItemIds(cartItemIds);
        form.setReceiverName("测试收货人");
        form.setReceiverPhone("13800000000");
        form.setReceiverAddress("测试地址 3 栋 402");
        return form;
    }

    /**
     * 创建管理员用户（ADMIN 可修改任意商品，便于构造测试场景）
     */
    private User createMerchantUser() {
        User user = new User();
        user.setUsername("order_admin_" + java.util.UUID.randomUUID().toString().substring(0, 8));
        user.setPassword("$2a$10$testtesttesttesttesttest");
        user.setNickname("订单测试管理员");
        user.setRole("ADMIN");
        user.setStatus(1);
        userMapper.insert(user);
        return user;
    }

    /**
     * 创建测试用户
     */
    private User createUser(String username) {
        User user = new User();
        user.setUsername(username);
        user.setPassword("$2a$10$testtesttesttesttesttest");
        user.setNickname("订单测试用户");
        user.setRole("USER");
        user.setStatus(1);
        userMapper.insert(user);
        return user;
    }

    /**
     * 创建测试商品
     */
    private Long createGoods(String name, String price, int stock) {
        User merchant = new User();
        merchant.setUsername("order_merchant_" + java.util.UUID.randomUUID().toString().substring(0, 8));
        merchant.setPassword("$2a$10$testtesttesttesttesttest");
        merchant.setNickname("订单测试商家");
        merchant.setRole("MERCHANT");
        merchant.setStatus(1);
        userMapper.insert(merchant);

        GoodsForm form = new GoodsForm();
        form.setName(name);
        form.setAuthor("测试作者");
        form.setPublisher("测试出版社");
        form.setPrice(new BigDecimal(price));
        form.setConditionGrade("GOOD");
        form.setConditionDesc("八成新测试用书");
        form.setCoverImage("/img/covers/cover1.svg");
        form.setCategoryId(1L);
        form.setStock(stock);
        form.setStatus(1);
        return goodsService.create(form, merchant);
    }
}
