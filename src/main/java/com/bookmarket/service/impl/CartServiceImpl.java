package com.bookmarket.service.impl;

import com.bookmarket.dto.CartMergeItemForm;
import com.bookmarket.entity.BookGoods;
import com.bookmarket.entity.CartItem;
import com.bookmarket.exception.BizException;
import com.bookmarket.mapper.BookGoodsMapper;
import com.bookmarket.mapper.CartItemMapper;
import com.bookmarket.service.CartService;
import com.bookmarket.vo.CartItemVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 购物车业务层实现类
 *
 * <p>实现购物车全流程操作（加购/列表/改数量/删除/勾选/本地合并），
 * 全部方法强制按 userId 隔离数据，防止越权访问他人购物车。</p>
 *
 * @author book-market
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CartServiceImpl implements CartService {

    /** 购物车 Mapper */
    private final CartItemMapper cartItemMapper;

    /** 商品 Mapper（校验商品状态/库存/价格） */
    private final BookGoodsMapper goodsMapper;

    /**
     * 查询用户购物车列表（联表商品信息聚合为 VO）
     *
     * @param userId 用户ID
     * @return 购物车展示列表
     */
    @Override
    public List<CartItemVO> listItems(Long userId) {
        // 1. 查询用户全部购物车记录（用户数据隔离）
        List<CartItem> cartItems = cartItemMapper.selectByUserId(userId);
        if (cartItems.isEmpty()) {
            return new ArrayList<>();
        }
        // 2. 批量查询商品信息，避免 N+1 查询
        List<Long> goodsIds = cartItems.stream().map(CartItem::getGoodsId).collect(Collectors.toList());
        Map<Long, BookGoods> goodsMap = goodsMapper.selectByIds(goodsIds).stream()
                .collect(Collectors.toMap(BookGoods::getId, Function.identity()));
        // 3. 组装购物车展示 VO
        List<CartItemVO> voList = new ArrayList<>();
        for (CartItem item : cartItems) {
            BookGoods goods = goodsMap.get(item.getGoodsId());
            if (goods == null) {
                continue; // 商品已被删除则跳过该条目
            }
            CartItemVO vo = new CartItemVO();
            vo.setCartItemId(item.getId());
            vo.setGoodsId(goods.getId());
            vo.setName(goods.getName());
            vo.setCoverImage(goods.getCoverImage());
            vo.setPrice(goods.getPrice());
            vo.setConditionGrade(goods.getConditionGrade());
            vo.setCount(item.getCount());
            vo.setChecked(item.getChecked());
            vo.setStock(goods.getStock());
            vo.setGoodsStatus(goods.getStatus());
            voList.add(vo);
        }
        return voList;
    }

    /**
     * 添加商品到购物车（重复加购自动累加数量）
     *
     * @param userId  用户ID
     * @param goodsId 商品ID
     * @param count   购买数量
     */
    @Override
    public void add(Long userId, Long goodsId, Integer count) {
        // 1. 数量合法性校验
        if (count == null || count < 1) {
            throw new BizException(400, "购买数量至少为 1");
        }
        // 2. 商品存在性与上架状态校验
        BookGoods goods = getOnSaleGoods(goodsId);
        // 3. 重复加购检测：已存在则累加数量，否则新增记录
        CartItem exist = cartItemMapper.selectByUserIdAndGoodsId(userId, goodsId);
        int newCount;
        if (exist != null) {
            newCount = exist.getCount() + count;
            checkStockLimit(goods, newCount);
            cartItemMapper.updateCount(exist.getId(), newCount);
        } else {
            checkStockLimit(goods, count);
            CartItem item = new CartItem();
            item.setUserId(userId);
            item.setGoodsId(goodsId);
            item.setCount(count);
            item.setChecked(1);
            cartItemMapper.insert(item);
        }
        log.info("加入购物车：userId={}, goodsId={}, count={}", userId, goodsId, count);
    }

    /**
     * 修改购物车商品数量
     *
     * @param userId     用户ID（归属校验）
     * @param cartItemId 购物车记录ID
     * @param count      新数量
     */
    @Override
    public void updateCount(Long userId, Long cartItemId, Integer count) {
        // 1. 数量合法性校验
        if (count == null || count < 1) {
            throw new BizException(400, "购买数量至少为 1");
        }
        // 2. 归属校验：仅能修改本人购物车
        CartItem item = getOwnedCartItem(userId, cartItemId);
        // 3. 库存上限校验
        BookGoods goods = getOnSaleGoods(item.getGoodsId());
        checkStockLimit(goods, count);
        // 4. 更新数量
        cartItemMapper.updateCount(cartItemId, count);
    }

    /**
     * 更新勾选状态
     *
     * @param userId     用户ID（归属校验）
     * @param cartItemId 购物车记录ID
     * @param checked    是否勾选
     */
    @Override
    public void updateChecked(Long userId, Long cartItemId, Boolean checked) {
        CartItem item = getOwnedCartItem(userId, cartItemId);
        cartItemMapper.updateChecked(item.getId(), checked != null && checked ? 1 : 0);
    }

    /**
     * 批量更新勾选状态（全选/取消全选）
     *
     * @param userId      用户ID
     * @param cartItemIds 购物车记录ID列表
     * @param checked     是否勾选
     * @return 实际更新条数
     */
    @Override
    public int updateCheckedBatch(Long userId, List<Long> cartItemIds, Boolean checked) {
        if (cartItemIds == null || cartItemIds.isEmpty()) {
            return 0;
        }
        // 归属隔离由 SQL 的 user_id 条件保证：传入他人记录 ID 不会被更新
        int updated = cartItemMapper.updateCheckedBatch(userId, cartItemIds,
                checked != null && checked ? 1 : 0);
        log.info("批量更新勾选状态：userId={}, 请求 {} 条，实际更新 {} 条，checked={}",
                userId, cartItemIds.size(), updated, checked);
        return updated;
    }

    /**
     * 删除购物车商品（支持批量）
     *
     * @param userId      用户ID（归属校验）
     * @param cartItemIds 购物车记录ID列表
     */
    @Override
    public void delete(Long userId, List<Long> cartItemIds) {
        if (cartItemIds == null || cartItemIds.isEmpty()) {
            throw new BizException(400, "请选择要删除的商品");
        }
        // 逐条校验归属后再批量删除，防止越权删除他人购物车
        for (Long cartItemId : cartItemIds) {
            getOwnedCartItem(userId, cartItemId);
        }
        cartItemMapper.deleteByIds(cartItemIds);
    }

    /**
     * 合并本地购物车到服务端（登录时双向同步）
     *
     * <p>规则：服务端已有商品累加数量（不超过库存），不存在的新增记录；
     * 下架/删除商品跳过合并。</p>
     *
     * @param userId     用户ID
     * @param localItems 本地购物车项
     */
    @Override
    public void mergeLocal(Long userId, List<CartMergeItemForm> localItems) {
        if (localItems == null || localItems.isEmpty()) {
            return;
        }
        for (CartMergeItemForm local : localItems) {
            // 校验商品可用性（存在且上架），无效商品直接跳过
            BookGoods goods;
            try {
                goods = getOnSaleGoods(local.getGoodsId());
            } catch (BizException e) {
                continue;
            }
            // 售罄商品不合并：历史缺陷用 Math.max(stock, 1) 兜底，
            // 库存为 0 时会把数量写成 1，用户看到「有货」但下单必然失败
            if (goods.getStock() == null || goods.getStock() <= 0) {
                continue;
            }
            int localCount = local.getCount() == null || local.getCount() < 1 ? 1 : local.getCount();
            CartItem exist = cartItemMapper.selectByUserIdAndGoodsId(userId, local.getGoodsId());
            if (exist != null) {
                // 服务端已存在：累加数量（库存封顶）
                int merged = Math.min(exist.getCount() + localCount, goods.getStock());
                cartItemMapper.updateCount(exist.getId(), merged);
            } else {
                // 服务端不存在：新增记录
                CartItem item = new CartItem();
                item.setUserId(userId);
                item.setGoodsId(local.getGoodsId());
                item.setCount(Math.min(localCount, goods.getStock()));
                item.setChecked(1);
                cartItemMapper.insert(item);
            }
        }
        log.info("本地购物车合并完成：userId={}, mergedCount={}", userId, localItems.size());
    }

    /**
     * 统计用户购物车记录数（导航角标）
     *
     * @param userId 用户ID
     * @return 记录数
     */
    @Override
    public long count(Long userId) {
        return cartItemMapper.countByUserId(userId);
    }

    /* ==================== 私有辅助方法 ==================== */

    /**
     * 校验商品存在且上架，返回商品实体
     *
     * @param goodsId 商品ID
     * @return 商品实体
     */
    private BookGoods getOnSaleGoods(Long goodsId) {
        BookGoods goods = goodsMapper.selectById(goodsId);
        if (goods == null) {
            throw new BizException(404, "商品不存在或已删除");
        }
        if (goods.getStatus() == null || goods.getStatus() != 1) {
            throw new BizException(400, "商品已下架，无法加购");
        }
        return goods;
    }

    /**
     * 购买数量库存上限校验
     *
     * @param goods 商品实体
     * @param count 目标数量
     */
    private void checkStockLimit(BookGoods goods, int count) {
        if (count > goods.getStock()) {
            throw new BizException(400, "购买数量超过库存，当前库存 " + goods.getStock() + " 本");
        }
    }

    /**
     * 查询购物车记录并校验归属（防越权核心）
     *
     * @param userId     用户ID
     * @param cartItemId 购物车记录ID
     * @return 购物车记录
     */
    private CartItem getOwnedCartItem(Long userId, Long cartItemId) {
        CartItem item = cartItemMapper.selectById(cartItemId);
        if (item == null) {
            throw new BizException(404, "购物车记录不存在");
        }
        if (!userId.equals(item.getUserId())) {
            throw new BizException(403, "无权操作他人的购物车");
        }
        return item;
    }
}
