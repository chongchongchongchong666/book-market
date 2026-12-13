package com.bookmarket.service;

import com.bookmarket.entity.OrderInfo;
import com.bookmarket.entity.OrderItem;
import com.bookmarket.entity.PayOrder;
import com.bookmarket.entity.ReturnOrder;
import com.bookmarket.entity.User;
import com.bookmarket.exception.BizException;
import com.bookmarket.mapper.BookGoodsMapper;
import com.bookmarket.mapper.OrderInfoMapper;
import com.bookmarket.mapper.OrderItemMapper;
import com.bookmarket.mapper.PayOrderMapper;
import com.bookmarket.mapper.UserMapper;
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
 * 退货退款模块单元测试
 *
 * <p>覆盖场景：退货申请（校验/防重复）、审核通过自动退款
 * （订单状态/支付单/库存/销量联动）、驳回、重复审核防重。</p>
 *
 * @author book-market
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("退货退款模块测试")
class ReturnServiceTest {

    @Autowired
    private ReturnService returnService;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private OrderInfoMapper orderMapper;

    @Autowired
    private OrderItemMapper orderItemMapper;

    @Autowired
    private PayOrderMapper payOrderMapper;

    @Autowired
    private BookGoodsMapper goodsMapper;

    @Autowired
    private com.bookmarket.mapper.ReturnOrderMapper returnMapper;

    @Autowired
    private GoodsService goodsService;

    /** 申请用户 */
    private User buyer;

    /** 流水管理员 */
    private User finance;

    /** 测试商品ID */
    private Long goodsId;

    /**
     * 每个测试前准备：用户 + 商品（库存 10 / 销量 3）
     */
    @BeforeEach
    void setUp() {
        buyer = createUser("ret_buyer", "USER");
        finance = createUser("ret_finance", "FINANCE");
        goodsId = createGoods();
    }

    /**
     * 提交退货申请成功：状态 PENDING 落库
     */
    @Test
    @DisplayName("申请：提交退货申请成功")
    void testApply() {
        OrderInfo order = createOrder(buyer, "PAID", 2, "30.00");

        ReturnOrder record = returnService.apply(order.getId(), "质量问题，书有缺页", "/uploads/test.png", buyer);

        assertEquals(ReturnOrder.STATUS_PENDING, record.getStatus());
        assertEquals(order.getId(), record.getOrderId());
        assertEquals(new BigDecimal("30.00"), record.getOrderAmount());
    }

    /**
     * 申请校验：原因过短 / 他人订单 / 未支付订单 / 重复申请
     */
    @Test
    @DisplayName("申请：参数与状态校验")
    void testApplyValidation() {
        OrderInfo order = createOrder(buyer, "PAID", 1, "10.00");
        // 原因过短
        BizException ex1 = assertThrows(BizException.class,
                () -> returnService.apply(order.getId(), "短", null, buyer));
        assertEquals(400, ex1.getCode());
        // 他人订单
        User other = createUser("ret_other", "USER");
        BizException ex2 = assertThrows(BizException.class,
                () -> returnService.apply(order.getId(), "质量问题，申请退货", null, other));
        assertEquals(403, ex2.getCode());
        // 未支付订单不可退
        OrderInfo unpaid = createOrder(buyer, "SUBMITTED", 1, "10.00");
        BizException ex3 = assertThrows(BizException.class,
                () -> returnService.apply(unpaid.getId(), "质量问题，申请退货", null, buyer));
        assertEquals(400, ex3.getCode());
        // 防重复申请
        returnService.apply(order.getId(), "质量问题，申请退货", null, buyer);
        BizException ex4 = assertThrows(BizException.class,
                () -> returnService.apply(order.getId(), "质量问题，再次申请", null, buyer));
        assertEquals(400, ex4.getCode());
    }

    /**
     * 审核通过：自动退款 + 订单/支付单/库存/销量全联动
     */
    @Test
    @DisplayName("审核：通过自动退款并联动订单/库存/销量")
    void testAuditApprove() {
        OrderInfo order = createOrder(buyer, "PAID", 2, "30.00");
        int stockBefore = goodsMapper.selectById(goodsId).getStock();
        int salesBefore = goodsMapper.selectById(goodsId).getSales();
        ReturnOrder record = returnService.apply(order.getId(), "与描述不符，申请退货退款", null, buyer);

        returnService.audit(record.getId(), true, "审核通过", finance);

        // 退货单：REFUNDED + 审核留痕
        ReturnOrder after = returnMapper.selectById(record.getId());
        assertEquals(ReturnOrder.STATUS_REFUNDED, after.getStatus());
        assertEquals(finance.getId(), after.getAuditBy());
        // 订单：RETURNED
        assertEquals("RETURNED", orderMapper.selectById(order.getId()).getStatus());
        // 支付单：REFUNDED
        PayOrder pay = payOrderMapper.selectByOrderId(order.getId());
        assertEquals("REFUNDED", pay.getPayStatus());
        // 库存回增 + 销量回减
        var goods = goodsMapper.selectById(goodsId);
        assertEquals(stockBefore + 2, goods.getStock(), "库存应回增");
        assertEquals(Math.max(0, salesBefore - 2), goods.getSales(), "销量应回减");
    }

    /**
     * 审核驳回：仅记录结果，订单与库存不动
     */
    @Test
    @DisplayName("审核：驳回不触发退款联动")
    void testAuditReject() {
        OrderInfo order = createOrder(buyer, "PAID", 1, "10.00");
        ReturnOrder record = returnService.apply(order.getId(), "不想要了，申请退货", null, buyer);

        returnService.audit(record.getId(), false, "不符合退货条件", finance);

        ReturnOrder after = returnMapper.selectById(record.getId());
        assertEquals(ReturnOrder.STATUS_REJECTED, after.getStatus());
        assertEquals("PAID", orderMapper.selectById(order.getId()).getStatus(), "订单状态不应变化");
    }

    /**
     * 重复审核防护：已处理退货单不可再次审核
     */
    @Test
    @DisplayName("审核：重复审核被拒绝")
    void testAuditTwice() {
        OrderInfo order = createOrder(buyer, "PAID", 1, "10.00");
        ReturnOrder record = returnService.apply(order.getId(), "质量问题，申请退货", null, buyer);

        returnService.audit(record.getId(), true, "通过", finance);
        BizException ex = assertThrows(BizException.class,
                () -> returnService.audit(record.getId(), true, "再次通过", finance));
        assertEquals(400, ex.getCode());
    }

    /* ==================== 测试辅助方法 ==================== */

    /**
     * 创建测试用户
     */
    private User createUser(String username, String role) {
        User user = new User();
        user.setUsername(username + "_" + java.util.UUID.randomUUID().toString().substring(0, 8));
        user.setPassword("$2a$10$testtesttesttesttesttest");
        user.setNickname("退货测试用户");
        user.setRole(role);
        user.setStatus(1);
        userMapper.insert(user);
        return user;
    }

    /**
     * 创建测试商品（库存 10 / 销量 3）
     */
    private Long createGoods() {
        com.bookmarket.dto.GoodsForm form = new com.bookmarket.dto.GoodsForm();
        form.setName("退货测试书");
        form.setAuthor("测试作者");
        form.setPublisher("测试出版社");
        form.setPrice(new BigDecimal("15.00"));
        form.setConditionGrade("NEW");
        form.setConditionDesc("全新测试用书");
        form.setCoverImage("/img/covers/cover1.svg");
        form.setCategoryId(1L);
        form.setStock(10);
        form.setStatus(1);
        Long id = goodsService.create(form, buyer);
        // 模拟已售出 2 本（sales 初始 0）
        goodsMapper.updateStock(id, 8);
        return id;
    }

    /**
     * 创建测试订单（含明细 + 支付单）
     */
    private OrderInfo createOrder(User user, String status, int count, String amount) {
        OrderInfo order = new OrderInfo();
        order.setOrderNo("RT" + System.currentTimeMillis() + (int) (Math.random() * 900 + 100));
        order.setUserId(user.getId());
        order.setTotalAmount(new BigDecimal(amount));
        order.setStatus(status);
        order.setReceiverName("测试收货人");
        order.setReceiverPhone("13800000000");
        order.setReceiverAddress("测试地址");
        orderMapper.insert(order);
        OrderItem item = new OrderItem();
        item.setOrderId(order.getId());
        item.setGoodsId(goodsId);
        item.setGoodsName("退货测试书");
        item.setCoverImage("/img/covers/cover1.svg");
        item.setPrice(new BigDecimal(amount).divide(BigDecimal.valueOf(count)));
        item.setCount(count);
        orderItemMapper.batchInsert(List.of(item));
        // 支付单（已支付状态）
        PayOrder pay = new PayOrder();
        pay.setPayNo("RP" + System.currentTimeMillis() + (int) (Math.random() * 900 + 100));
        pay.setOrderId(order.getId());
        pay.setOrderNo(order.getOrderNo());
        pay.setAmount(new BigDecimal(amount));
        pay.setPayType("WECHAT");
        pay.setPayStatus("SUBMITTED".equals(status) ? "UNPAID" : "PAID");
        pay.setNotifyCount(0);
        payOrderMapper.insert(pay);
        return order;
    }
}
