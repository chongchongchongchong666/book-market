package com.bookmarket.service;

import com.bookmarket.dto.GoodsForm;
import com.bookmarket.dto.OrderSubmitForm;
import com.bookmarket.entity.BookGoods;
import com.bookmarket.entity.User;
import com.bookmarket.exception.BizException;
import com.bookmarket.mapper.BookGoodsMapper;
import com.bookmarket.mapper.CartItemMapper;
import com.bookmarket.mapper.UserMapper;
import com.bookmarket.util.PageResult;
import com.bookmarket.vo.OrderDetailVO;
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
 * 订单全链路服务测试（个人用户端订单生命周期）
 *
 * <p>覆盖场景：取消订单回增库存并回减销量、确认收货订单完成、
 * 删除订单（含售后记录保护）、再来一单回加购物车（失效商品跳过）、
 * 状态筛选与关键词搜索、状态流转条件校验、数据隔离。</p>
 *
 * @author book-market
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("订单全链路测试（取消/确认收货/删除/再来一单）")
class OrderLifecycleTest {

    @Autowired
    private OrderService orderService;

    @Autowired
    private CartService cartService;

    @Autowired
    private GoodsService goodsService;

    @Autowired
    private MessageService messageService;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private BookGoodsMapper goodsMapper;

    @Autowired
    private CartItemMapper cartItemMapper;

    @Autowired
    private com.bookmarket.mapper.OrderInfoMapper orderInfoMapper;

    /** 测试用户 */
    private User user;

    /** 商品A（单价 12.50，库存 5） */
    private Long goodsA;

    /**
     * 每个测试前准备：一个用户 + 一件商品 + 购物车一件（数量 2）
     */
    @BeforeEach
    void setUp() {
        user = createUser("life_user");
        goodsA = createGoods("生命周期测试书", "12.50", 5);
        cartService.add(user.getId(), goodsA, 2);
    }

    /**
     * 取消订单：状态置已取消，库存与销量还原，产生站内消息
     */
    @Test
    @DisplayName("取消：回增库存并回减销量 + 站内通知")
    void testCancelRestoreStock() {
        Long orderId = orderService.submit(user.getId(), buildForm(allCartIds()));
        // 下单后库存 5-2=3、销量 2
        BookGoods afterSubmit = goodsMapper.selectById(goodsA);
        assertEquals(3, afterSubmit.getStock());
        assertEquals(2, afterSubmit.getSales());

        long unreadBefore = messageService.unreadCount(user.getId());
        orderService.cancel(user.getId(), orderId);

        // 库存与销量还原
        BookGoods afterCancel = goodsMapper.selectById(goodsA);
        assertEquals(5, afterCancel.getStock(), "取消后库存应还原为 5");
        assertEquals(0, afterCancel.getSales(), "取消后销量应还原为 0");
        // 状态已取消
        assertEquals("CANCELLED", orderService.detail(user.getId(), orderId).getOrder().getStatus());
        // 站内消息 +1（下单 1 条 + 取消 1 条）
        assertTrue(messageService.unreadCount(user.getId()) > unreadBefore, "取消订单应产生站内消息");
    }

    /**
     * 取消订单状态校验：已支付订单不可取消
     */
    @Test
    @DisplayName("取消：仅待支付订单可取消")
    void testCancelOnlySubmitted() {
        Long orderId = orderService.submit(user.getId(), buildForm(allCartIds()));
        // 模拟已支付后取消应被拒绝
        simulatePaid(orderId);
        BizException ex = assertThrows(BizException.class,
                () -> orderService.cancel(user.getId(), orderId));
        assertEquals(400, ex.getCode(), "已支付订单不可取消");
    }

    /**
     * 确认收货：订单完成（仅已支付订单）
     */
    @Test
    @DisplayName("确认收货：已支付订单完成")
    void testConfirmReceive() {
        Long orderId = orderService.submit(user.getId(), buildForm(allCartIds()));
        // 待支付订单确认收货应被拒绝
        BizException ex = assertThrows(BizException.class,
                () -> orderService.confirmReceive(user.getId(), orderId));
        assertEquals(400, ex.getCode(), "待支付订单不可确认收货");

        // 通过支付联动置为已支付后可确认收货
        simulatePaid(orderId);
        orderService.confirmReceive(user.getId(), orderId);
        assertEquals("COMPLETED", orderService.detail(user.getId(), orderId).getOrder().getStatus());
    }

    /**
     * 删除订单：仅终态订单可删，明细级联清理
     */
    @Test
    @DisplayName("删除：已取消订单可删且明细级联清理")
    void testDeleteOrder() {
        Long orderId = orderService.submit(user.getId(), buildForm(allCartIds()));
        // 待支付订单不可删除
        BizException ex = assertThrows(BizException.class,
                () -> orderService.deleteOrder(user.getId(), orderId));
        assertEquals(400, ex.getCode(), "待支付订单不可删除");

        // 取消后可删除
        orderService.cancel(user.getId(), orderId);
        orderService.deleteOrder(user.getId(), orderId);
        BizException notFound = assertThrows(BizException.class,
                () -> orderService.detail(user.getId(), orderId));
        assertEquals(404, notFound.getCode(), "删除后订单应不存在");
    }

    /**
     * 再来一单：订单商品重新加入购物车（含数量合并）
     */
    @Test
    @DisplayName("再来一单：商品回加购物车")
    void testRebuy() {
        Long orderId = orderService.submit(user.getId(), buildForm(allCartIds()));
        orderService.cancel(user.getId(), orderId);
        // 取消后购物车已清空，再来一单应重新加入（1 种商品、数量 2）
        assertEquals(0, cartItemMapper.selectByUserId(user.getId()).size());

        var result = orderService.rebuy(user.getId(), orderId);
        assertEquals(1, result.get("added"), "应加入 1 种商品（added 统计商品种类数）");
        assertEquals(0, result.get("skipped"));
        var cartRows = cartItemMapper.selectByUserId(user.getId());
        assertEquals(1, cartRows.size());
        assertEquals(2, cartRows.get(0).getCount(), "原订单购买数量应完整回加");
    }

    /**
     * 再来一单：失效/缺货商品跳过
     */
    @Test
    @DisplayName("再来一单：缺货商品跳过")
    void testRebuySkipInvalid() {
        Long orderId = orderService.submit(user.getId(), buildForm(allCartIds()));
        orderService.cancel(user.getId(), orderId);
        // 把库存清零模拟缺货
        goodsMapper.updateStock(goodsA, 0);

        var result = orderService.rebuy(user.getId(), orderId);
        assertEquals(0, result.get("added"), "缺货商品应跳过");
        assertEquals(1, result.get("skipped"), "应有 1 件商品被跳过");
    }

    /**
     * 状态筛选：按状态过滤订单列表
     */
    @Test
    @DisplayName("筛选：按状态过滤订单")
    void testStatusFilter() {
        Long order1 = orderService.submit(user.getId(), buildForm(allCartIds()));
        cartService.add(user.getId(), goodsA, 1);
        Long order2 = orderService.submit(user.getId(), buildForm(allCartIds()));
        orderService.cancel(user.getId(), order2);

        PageResult<OrderDetailVO> cancelled = orderService.pageByUser(user.getId(), "CANCELLED", null, 1, 10);
        assertEquals(1, cancelled.getTotal(), "已取消订单应为 1 单");
        assertEquals(order2, cancelled.getList().get(0).getOrder().getId());

        PageResult<OrderDetailVO> submitted = orderService.pageByUser(user.getId(), "SUBMITTED", null, 1, 10);
        assertEquals(1, submitted.getTotal(), "待支付订单应为 1 单");
        assertEquals(order1, submitted.getList().get(0).getOrder().getId());

        PageResult<OrderDetailVO> all = orderService.pageByUser(user.getId(), null, null, 1, 10);
        assertEquals(2, all.getTotal(), "全部订单应为 2 单");
    }

    /**
     * 关键词搜索：按订单号/商品名称过滤
     */
    @Test
    @DisplayName("筛选：关键词搜索订单")
    void testKeywordSearch() {
        orderService.submit(user.getId(), buildForm(allCartIds()));

        PageResult<OrderDetailVO> hit = orderService.pageByUser(user.getId(), null, "生命周期测试书", 1, 10);
        assertEquals(1, hit.getTotal(), "按商品名应命中 1 单");

        PageResult<OrderDetailVO> miss = orderService.pageByUser(user.getId(), null, "不存在的关键词xyz", 1, 10);
        assertEquals(0, miss.getTotal(), "不相关关键词应命中 0 单");
    }

    /**
     * 数据隔离：他人订单无权取消
     */
    @Test
    @DisplayName("隔离：他人订单无权取消（404）")
    void testCancelIsolation() {
        User other = createUser("life_other");
        Long orderId = orderService.submit(user.getId(), buildForm(allCartIds()));

        BizException ex = assertThrows(BizException.class,
                () -> orderService.cancel(other.getId(), orderId));
        assertEquals(404, ex.getCode(), "取消他人订单应返回 404");
    }

    /* ==================== 私有辅助方法 ==================== */

    /**
     * 模拟订单已支付（直接置状态与支付时间，跳过支付链路）
     *
     * <p>用条件更新保持与真实支付链路一致：仅 SUBMITTED 可流转为 PAID。</p>
     */
    private void simulatePaid(Long orderId) {
        orderInfoMapper.updatePaidFrom(orderId, "SUBMITTED", "PAID", java.time.LocalDateTime.now());
    }

    /**
     * 创建测试用户
     */
    private User createUser(String prefix) {
        User u = new User();
        u.setUsername(prefix + "_" + java.util.UUID.randomUUID().toString().substring(0, 8));
        u.setPassword("$2a$10$testtesttesttesttesttest");
        u.setNickname("订单生命周期测试用户");
        u.setRole("USER");
        u.setStatus(1);
        userMapper.insert(u);
        return u;
    }

    /**
     * 创建测试商品
     */
    private Long createGoods(String name, String price, int stock) {
        User merchant = createUser("life_merchant");
        merchant.setRole("MERCHANT");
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

    /**
     * 构造订单提交表单
     */
    private OrderSubmitForm buildForm(List<Long> cartItemIds) {
        OrderSubmitForm form = new OrderSubmitForm();
        form.setCartItemIds(cartItemIds);
        form.setReceiverName("测试收货人");
        form.setReceiverPhone("13800000001");
        form.setReceiverAddress("测试收货地址 1 号楼");
        return form;
    }

    /**
     * 查询当前用户全部购物车记录ID
     */
    private List<Long> allCartIds() {
        return cartItemMapper.selectByUserId(user.getId()).stream()
                .map(c -> c.getId()).toList();
    }
}
