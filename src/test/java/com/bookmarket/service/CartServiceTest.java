package com.bookmarket.service;

import com.bookmarket.dto.CartMergeItemForm;
import com.bookmarket.dto.GoodsForm;
import com.bookmarket.entity.BookGoods;
import com.bookmarket.entity.User;
import com.bookmarket.exception.BizException;
import com.bookmarket.mapper.UserMapper;
import com.bookmarket.vo.CartItemVO;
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
 * 购物车模块单元测试
 *
 * <p>覆盖场景：加购、重复加购累加、修改数量、删除（单条/批量）、勾选、
 * 本地购物车合并（双向同步）、库存上限校验、用户数据隔离（越权防护）。</p>
 *
 * @author book-market
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("购物车模块测试")
class CartServiceTest {

    @Autowired
    private CartService cartService;

    @Autowired
    private GoodsService goodsService;

    @Autowired
    private UserMapper userMapper;

    /** 测试用户 A */
    private User userA;

    /** 测试用户 B（数据隔离校验用） */
    private User userB;

    /** 测试商品ID */
    private Long goodsId;

    /**
     * 每个测试前准备：两个用户 + 一件库存 5 的商品
     */
    @BeforeEach
    void setUp() {
        userA = createUser("cart_user_a");
        userB = createUser("cart_user_b");
        // 创建商品：库存 5，价格 12.50
        GoodsForm form = new GoodsForm();
        form.setName("测试购物车用书");
        form.setAuthor("测试作者");
        form.setPublisher("测试出版社");
        form.setPrice(new BigDecimal("12.50"));
        form.setConditionGrade("GOOD");
        form.setConditionDesc("八成新测试用书");
        form.setCoverImage("/img/covers/cover1.svg");
        form.setCategoryId(1L);
        form.setStock(5);
        form.setStatus(1);
        goodsId = goodsService.create(form, createMerchant());
    }

    /**
     * 加购：新增购物车记录成功
     */
    @Test
    @DisplayName("加购：加入购物车成功")
    void testAddToCart() {
        cartService.add(userA.getId(), goodsId, 2);
        List<CartItemVO> items = cartService.listItems(userA.getId());
        assertEquals(1, items.size());
        assertEquals(2, items.get(0).getCount());
        assertEquals(goodsId, items.get(0).getGoodsId());
    }

    /**
     * 加购：同一商品重复加购自动累加数量
     */
    @Test
    @DisplayName("加购：重复加购同一商品累加数量")
    void testAddSameGoodsTwice() {
        cartService.add(userA.getId(), goodsId, 2);
        cartService.add(userA.getId(), goodsId, 3);
        List<CartItemVO> items = cartService.listItems(userA.getId());
        assertEquals(1, items.size(), "同一商品应只有一条购物车记录");
        assertEquals(5, items.get(0).getCount(), "数量应累加为 2+3=5");
    }

    /**
     * 加购：数量超过库存时拒绝
     */
    @Test
    @DisplayName("加购：超过库存上限被拒绝")
    void testAddExceedStock() {
        BizException ex = assertThrows(BizException.class,
                () -> cartService.add(userA.getId(), goodsId, 6));
        assertEquals(400, ex.getCode(), "超库存加购应返回 400");
    }

    /**
     * 修改数量：合法修改成功
     */
    @Test
    @DisplayName("修改数量：购物车数量修改成功")
    void testUpdateCount() {
        cartService.add(userA.getId(), goodsId, 1);
        Long cartItemId = cartService.listItems(userA.getId()).get(0).getCartItemId();

        cartService.updateCount(userA.getId(), cartItemId, 3);
        assertEquals(3, cartService.listItems(userA.getId()).get(0).getCount());
    }

    /**
     * 修改数量：数量为 0 或负数时拒绝
     */
    @Test
    @DisplayName("修改数量：非法数量被拒绝")
    void testUpdateCountInvalid() {
        cartService.add(userA.getId(), goodsId, 1);
        Long cartItemId = cartService.listItems(userA.getId()).get(0).getCartItemId();

        assertThrows(BizException.class, () -> cartService.updateCount(userA.getId(), cartItemId, 0));
        assertThrows(BizException.class, () -> cartService.updateCount(userA.getId(), cartItemId, -1));
    }

    /**
     * 数据隔离：用户 B 无法修改用户 A 的购物车（越权 403）
     */
    @Test
    @DisplayName("数据隔离：无法操作他人购物车")
    void testUserIsolation() {
        cartService.add(userA.getId(), goodsId, 1);
        Long cartItemId = cartService.listItems(userA.getId()).get(0).getCartItemId();

        // 用户 B 修改用户 A 的购物车 -> 越权异常
        BizException ex = assertThrows(BizException.class,
                () -> cartService.updateCount(userB.getId(), cartItemId, 3));
        assertEquals(403, ex.getCode(), "越权操作应返回 403");

        // 用户 B 删除用户 A 的购物车 -> 越权异常
        assertThrows(BizException.class,
                () -> cartService.delete(userB.getId(), List.of(cartItemId)));

        // 数据未被篡改
        assertEquals(1, cartService.listItems(userA.getId()).get(0).getCount());
    }

    /**
     * 删除：单条删除与批量删除
     */
    @Test
    @DisplayName("删除：单条与批量删除购物车记录")
    void testDeleteItems() {
        // 两件不同商品
        Long goodsId2 = createGoods("第二本书");
        cartService.add(userA.getId(), goodsId, 1);
        cartService.add(userA.getId(), goodsId2, 1);
        assertEquals(2, cartService.listItems(userA.getId()).size());

        // 单条删除
        Long firstId = cartService.listItems(userA.getId()).get(0).getCartItemId();
        cartService.delete(userA.getId(), List.of(firstId));
        assertEquals(1, cartService.listItems(userA.getId()).size());

        // 批量删除
        Long secondId = cartService.listItems(userA.getId()).get(0).getCartItemId();
        cartService.delete(userA.getId(), List.of(secondId));
        assertEquals(0, cartService.listItems(userA.getId()).size());
    }

    /**
     * 勾选：切换勾选状态（批量结算依据）
     */
    @Test
    @DisplayName("勾选：切换勾选状态成功")
    void testUpdateChecked() {
        cartService.add(userA.getId(), goodsId, 1);
        Long cartItemId = cartService.listItems(userA.getId()).get(0).getCartItemId();
        assertEquals(1, cartService.listItems(userA.getId()).get(0).getChecked(), "默认应为勾选");

        cartService.updateChecked(userA.getId(), cartItemId, false);
        assertEquals(0, cartService.listItems(userA.getId()).get(0).getChecked());
    }

    /**
     * 本地购物车合并（双向同步）：新商品新增、已有商品累加
     */
    @Test
    @DisplayName("双向同步：本地购物车合并到服务端")
    void testMergeLocalCart() {
        Long goodsId2 = createGoods("合并测试书B");

        // 服务端已有 goodsId x1
        cartService.add(userA.getId(), goodsId, 1);
        // 本地暂存：goodsId x2 + goodsId2 x3
        CartMergeItemForm item1 = new CartMergeItemForm();
        item1.setGoodsId(goodsId);
        item1.setCount(2);
        CartMergeItemForm item2 = new CartMergeItemForm();
        item2.setGoodsId(goodsId2);
        item2.setCount(3);
        cartService.mergeLocal(userA.getId(), List.of(item1, item2));

        List<CartItemVO> items = cartService.listItems(userA.getId());
        assertEquals(2, items.size(), "合并后应有 2 种商品");
        for (CartItemVO vo : items) {
            if (vo.getGoodsId().equals(goodsId)) {
                assertEquals(3, vo.getCount(), "已有商品应累加 1+2=3");
            } else {
                assertEquals(3, vo.getCount(), "新增商品数量应为 3");
            }
        }
    }

    /**
     * 本地购物车合并：下架商品自动跳过
     */
    @Test
    @DisplayName("双向同步：下架商品不参与合并")
    void testMergeSkipOffShelf() {
        Long goodsId2 = createGoods("将下架的书");
        goodsService.updateStatus(goodsId2, 0, createMerchant());

        CartMergeItemForm item = new CartMergeItemForm();
        item.setGoodsId(goodsId2);
        item.setCount(2);
        cartService.mergeLocal(userA.getId(), List.of(item));

        assertEquals(0, cartService.listItems(userA.getId()).size(), "下架商品不应合并进购物车");
    }

    /**
     * 角标统计：购物车数量正确
     */
    @Test
    @DisplayName("角标：购物车记录数统计正确")
    void testCartCount() {
        assertEquals(0, cartService.count(userA.getId()));
        cartService.add(userA.getId(), goodsId, 1);
        assertEquals(1, cartService.count(userA.getId()));
    }

    /* ==================== 测试辅助方法 ==================== */

    /**
     * 创建测试用户（账号附加纳秒时间戳，避免跨测试用例唯一约束冲突）
     */
    private User createUser(String username) {
        User user = new User();
        user.setUsername(username + "_" + java.util.UUID.randomUUID().toString().substring(0, 8));
        user.setPassword("$2a$10$testtesttesttesttesttest");
        user.setNickname("测试用户");
        user.setRole("USER");
        user.setStatus(1);
        userMapper.insert(user);
        return user;
    }

    /**
     * 创建管理员用户（ADMIN 可操作任意商品，便于测试中下架商品等场景构造）
     */
    private User createMerchant() {
        User user = new User();
        user.setUsername("cart_admin_" + java.util.UUID.randomUUID().toString().substring(0, 8));
        user.setPassword("$2a$10$testtesttesttesttesttest");
        user.setNickname("测试管理员");
        user.setRole("ADMIN");
        user.setStatus(1);
        userMapper.insert(user);
        return user;
    }

    /**
     * 创建一件测试商品（库存 5）
     */
    private Long createGoods(String name) {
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
        return goodsService.create(form, createMerchant());
    }
}
