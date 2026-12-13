package com.bookmarket.service;

import com.bookmarket.dto.CartMergeItemForm;
import com.bookmarket.vo.CartItemVO;

import java.util.List;

/**
 * 购物车业务层接口
 *
 * <p>覆盖购物车全流程操作：加购、列表、修改数量、删除、勾选、
 * 本地购物车合并（双向同步）与角标统计。全部方法强制用户数据隔离。</p>
 *
 * @author book-market
 */
public interface CartService {

    /**
     * 查询用户购物车列表（联表商品信息，展示价格/成色/库存）
     *
     * @param userId 用户ID
     * @return 购物车展示列表
     */
    List<CartItemVO> listItems(Long userId);

    /**
     * 添加商品到购物车
     *
     * <p>业务规则：商品必须存在且上架；数量 ≥ 1 且不超过库存；
     * 重复加购同一商品时自动累加数量（唯一约束保护）。</p>
     *
     * @param userId  用户ID
     * @param goodsId 商品ID
     * @param count   购买数量
     */
    void add(Long userId, Long goodsId, Integer count);

    /**
     * 修改购物车商品数量
     *
     * @param userId     用户ID（归属校验）
     * @param cartItemId 购物车记录ID
     * @param count      新数量（1 ~ 商品库存）
     */
    void updateCount(Long userId, Long cartItemId, Integer count);

    /**
     * 更新勾选状态（批量结算勾选/取消）
     *
     * @param userId     用户ID（归属校验）
     * @param cartItemId 购物车记录ID
     * @param checked    是否勾选
     */
    void updateChecked(Long userId, Long cartItemId, Boolean checked);

    /**
     * 批量更新勾选状态（全选/取消全选）
     *
     * <p>一次请求完成全部勾选变更，替代逐条串行请求（N 次往返 → 1 次）。
     * 归属隔离由 SQL 的 user_id 条件保证，越权 ID 不会被更新。</p>
     *
     * @param userId      用户ID
     * @param cartItemIds 购物车记录ID列表
     * @param checked     是否勾选
     * @return 实际更新条数
     */
    int updateCheckedBatch(Long userId, List<Long> cartItemIds, Boolean checked);

    /**
     * 删除购物车商品（支持批量删除）
     *
     * @param userId      用户ID（归属校验）
     * @param cartItemIds 购物车记录ID列表
     */
    void delete(Long userId, List<Long> cartItemIds);

    /**
     * 合并本地购物车到服务端（登录时双向同步）
     *
     * <p>规则：服务端已存在的商品累加数量，不存在的新增记录；
     * 合并后清空前端本地存储（由前端完成）。</p>
     *
     * @param userId     用户ID
     * @param localItems 本地购物车项（goodsId + count）
     */
    void mergeLocal(Long userId, List<CartMergeItemForm> localItems);

    /**
     * 统计用户购物车记录数（导航角标）
     *
     * @param userId 用户ID
     * @return 记录数
     */
    long count(Long userId);
}
