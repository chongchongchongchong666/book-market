package com.bookmarket.service;

import com.bookmarket.dto.GoodsForm;
import com.bookmarket.dto.OrderSubmitForm;
import com.bookmarket.entity.User;
import com.bookmarket.exception.BizException;
import com.bookmarket.mapper.CartItemMapper;
import com.bookmarket.mapper.PayOrderMapper;
import com.bookmarket.entity.CartItem;
import com.bookmarket.entity.PayOrder;
import com.bookmarket.mapper.UserMapper;
import com.bookmarket.vo.PayStatusVO;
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
 * 模拟支付模块单元测试
 *
 * <p>覆盖场景：创建支付单（幂等/归属校验）、支付密码校验、
 * 支付确认与回调处理、重复通知幂等、订单状态联动更新、金额后端核验。</p>
 *
 * @author book-market
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("模拟支付模块测试")
class PayServiceTest {

    @Autowired
    private PayService payService;

    @Autowired
    private OrderService orderService;

    @Autowired
    private CartService cartService;

    @Autowired
    private GoodsService goodsService;

    @Autowired
    private PayOrderMapper payOrderMapper;

    @Autowired
    private CartItemMapper cartItemMapper;

    @Autowired
    private UserMapper userMapper;

    /** 测试用户 */
    private User user;

    /** 待支付订单ID */
    private Long orderId;

    /**
     * 每个测试前准备：用户 + 商品 + 购物车 + 下单（得到待支付订单）
     */
    @BeforeEach
    void setUp() {
        user = createUser("pay_user");
        Long goodsId = createGoods("支付测试用书", "12.50", 5);
        cartService.add(user.getId(), goodsId, 2);
        List<Long> cartIds = cartItemMapper.selectByUserId(user.getId()).stream().map(CartItem::getId).toList();
        OrderSubmitForm form = new OrderSubmitForm();
        form.setCartItemIds(cartIds);
        form.setReceiverName("支付测试用户");
        orderId = orderService.submit(user.getId(), form);
    }

    /**
     * 创建支付单：金额取订单后端计算金额（12.50×2=25.00）
     */
    @Test
    @DisplayName("创建：支付单金额由订单金额决定")
    void testCreatePayOrder() {
        PayStatusVO vo = payService.createPayOrder(orderId, user);

        assertNotNull(vo.getPayNo());
        assertEquals(new BigDecimal("25.00"), vo.getAmount(), "金额应为订单后端计算金额 25.00");
        assertEquals("UNPAID", vo.getPayStatus());
        assertEquals(0, vo.getNotifyCount());
    }

    /**
     * 创建支付单：幂等（重复创建返回同一支付单）
     */
    @Test
    @DisplayName("创建：幂等返回已有支付单")
    void testCreateIdempotent() {
        PayStatusVO first = payService.createPayOrder(orderId, user);
        PayStatusVO second = payService.createPayOrder(orderId, user);

        assertEquals(first.getPayNo(), second.getPayNo(), "同一订单应返回同一支付单");
    }

    /**
     * 归属校验：他人订单不可发起支付
     */
    @Test
    @DisplayName("创建：他人订单无权支付")
    void testCreateOthersOrder() {
        User other = createUser("pay_other");
        BizException ex = assertThrows(BizException.class,
                () -> payService.createPayOrder(orderId, other));
        assertEquals(404, ex.getCode());
    }

    /**
     * 支付确认：密码校验（格式错/密码错/正确）
     */
    @Test
    @DisplayName("确认：支付密码校验链路")
    void testPasswordCheck() {
        PayStatusVO pay = payService.createPayOrder(orderId, user);

        // 密码格式错误（非 6 位数字）
        BizException ex1 = assertThrows(BizException.class,
                () -> payService.confirmPay(pay.getPayNo(), "abc123", "WECHAT", user));
        assertEquals(400, ex1.getCode());

        // 密码错误（6 位但不匹配）
        BizException ex2 = assertThrows(BizException.class,
                () -> payService.confirmPay(pay.getPayNo(), "654321", "WECHAT", user));
        assertEquals(400, ex2.getCode());

        // 正确密码（演示密码 123456）-> 支付成功
        PayStatusVO result = payService.confirmPay(pay.getPayNo(), "123456", "WECHAT", user);
        assertEquals("PAID", result.getPayStatus());
    }

    /**
     * 支付确认：订单状态联动更新 SUBMITTED -> PAID，且支付方式真正落库
     */
    @Test
    @DisplayName("确认：订单状态联动更新为已支付，支付方式落库")
    void testOrderStatusUpdated() {
        PayStatusVO pay = payService.createPayOrder(orderId, user);
        PayStatusVO result = payService.confirmPay(pay.getPayNo(), "123456", "BALANCE", user);

        assertEquals("PAID", result.getPayStatus());
        assertEquals("PAID", result.getOrderStatus(), "订单状态应联动为 PAID");
        assertEquals("BALANCE", result.getPayType(), "响应应回显支付方式");
        assertNotNull(result.getPayTime(), "应记录支付成功时间");

        // 关键回归：支付方式必须落库，不能只存在于返回 VO
        // （历史缺陷：confirmPay 只 setPayType 到 VO，markPaid 用支付单旧值 NULL 覆盖，
        //   导致 pay_order.pay_type 永远为 NULL，流水报表支付渠道全部为空）
        PayOrder persisted = payOrderMapper.selectByPayNo(pay.getPayNo());
        assertEquals("BALANCE", persisted.getPayType(), "支付方式应持久化到 pay_order.pay_type");
    }

    /**
     * 回归：已取消订单不可支付（防库存双倍回增、账实不符）
     */
    @Test
    @DisplayName("回归：已取消订单不可发起支付")
    void testCancelledOrderCannotPay() {
        // 先进入收银台创建支付单，再取消订单（此时库存已回增）
        PayStatusVO pay = payService.createPayOrder(orderId, user);
        orderService.cancel(user.getId(), orderId);

        // 重新发起支付应被拒绝
        BizException create = assertThrows(BizException.class,
                () -> payService.createPayOrder(orderId, user));
        assertEquals(400, create.getCode(), "已取消订单应拒绝创建支付单");

        // 即使持有已创建的支付单，确认支付也必须失败且订单保持已取消
        BizException confirm = assertThrows(BizException.class,
                () -> payService.confirmPay(pay.getPayNo(), "123456", "WECHAT", user));
        assertEquals(400, confirm.getCode(), "已取消订单应拒绝支付确认");

        assertEquals("CANCELLED", orderService.detail(user.getId(), orderId).getOrder().getStatus(),
                "订单应保持已取消状态，不得被改成已支付");
        assertEquals("UNPAID", payOrderMapper.selectByPayNo(pay.getPayNo()).getPayStatus(),
                "支付单应回滚为未支付");
    }

    /**
     * 重复通知幂等：多次回调不重复更新订单，notify_count 累加留痕
     */
    @Test
    @DisplayName("回调：重复通知幂等处理")
    void testNotifyIdempotent() {
        PayStatusVO pay = payService.createPayOrder(orderId, user);
        payService.confirmPay(pay.getPayNo(), "123456", "WECHAT", user);

        // 模拟第三方重复通知 2 次
        PayStatusVO n1 = payService.handleNotify(pay.getPayNo(), null, user);
        PayStatusVO n2 = payService.handleNotify(pay.getPayNo(), null, user);

        assertEquals("PAID", n2.getPayStatus(), "状态保持 PAID");
        assertTrue(n2.getNotifyCount() >= 3, "通知次数应累加（1次确认+2次重复）");
    }

    /**
     * 已支付订单：不可重复发起支付
     */
    @Test
    @DisplayName("创建：已支付订单不可重复发起")
    void testPaidOrderCannotRepay() {
        PayStatusVO pay = payService.createPayOrder(orderId, user);
        payService.confirmPay(pay.getPayNo(), "123456", "WECHAT", user);

        BizException ex = assertThrows(BizException.class,
                () -> payService.createPayOrder(orderId, user));
        assertEquals(400, ex.getCode());
    }

    /**
     * 状态查询：支付单不存在报 404
     */
    @Test
    @DisplayName("查询：支付单不存在报 404")
    void testQueryMissing() {
        BizException ex = assertThrows(BizException.class,
                () -> payService.queryStatus("PAY_NOT_EXIST", user));
        assertEquals(404, ex.getCode());
    }

    /**
     * 越权防护：他人支付单不可查询、不可确认支付、不可触发回调
     */
    @Test
    @DisplayName("越权：他人支付单无权查询/确认/回调")
    void testOthersPayOrderForbidden() {
        PayStatusVO pay = payService.createPayOrder(orderId, user);
        User other = createUser("pay_other2");

        // 查询他人支付单
        BizException q = assertThrows(BizException.class,
                () -> payService.queryStatus(pay.getPayNo(), other));
        assertEquals(404, q.getCode(), "查询他人支付单应返回 404");

        // 确认他人支付单（即使密码正确）
        BizException c = assertThrows(BizException.class,
                () -> payService.confirmPay(pay.getPayNo(), "123456", "WECHAT", other));
        assertEquals(404, c.getCode(), "确认他人支付单应返回 404");

        // 触发他人支付单回调（伪造支付成功通知）
        BizException n = assertThrows(BizException.class,
                () -> payService.handleNotify(pay.getPayNo(), null, other));
        assertEquals(404, n.getCode(), "回调他人支付单应返回 404");

        // 订单状态未被篡改
        assertEquals("SUBMITTED", orderService.detail(user.getId(), orderId).getOrder().getStatus(),
                "越权调用后订单状态应保持待支付");
    }

    /* ==================== 测试辅助方法 ==================== */

    /**
     * 创建测试用户
     */
    private User createUser(String username) {
        User user = new User();
        user.setUsername(username + "_" + java.util.UUID.randomUUID().toString().substring(0, 8));
        user.setPassword("$2a$10$testtesttesttesttesttest");
        user.setNickname("支付测试用户");
        user.setRole("USER");
        user.setStatus(1);
        userMapper.insert(user);
        return user;
    }

    /**
     * 创建测试商品
     */
    private Long createGoods(String name, String price, int stock) {
        User merchant = createUser("pay_merchant");
        merchant.setRole("MERCHANT");

        GoodsForm form = new GoodsForm();
        form.setName(name);
        form.setAuthor("测试作者");
        form.setPublisher("测试出版社");
        form.setPrice(new BigDecimal(price));
        form.setConditionGrade("GOOD");
        form.setConditionDesc("八成新支付测试书");
        form.setCoverImage("/img/covers/cover1.svg");
        form.setCategoryId(1L);
        form.setStock(stock);
        form.setStatus(1);
        return goodsService.create(form, merchant);
    }
}
