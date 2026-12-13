package com.bookmarket.service;

import com.bookmarket.util.PageResult;
import com.bookmarket.vo.FavoriteVO;

/**
 * 商品收藏夹业务层接口
 *
 * <p>个人用户端收藏夹：收藏/取消收藏切换、收藏状态查询、收藏列表分页。</p>
 *
 * @author book-market
 */
public interface FavoriteService {

    /**
     * 收藏/取消收藏切换（幂等，重复调用翻转状态）
     *
     * @param userId  用户ID
     * @param goodsId 商品ID
     * @return 切换后是否已收藏
     */
    boolean toggle(Long userId, Long goodsId);

    /**
     * 查询用户对商品的收藏状态（详情页收藏按钮）
     *
     * @param userId  用户ID
     * @param goodsId 商品ID
     * @return true 已收藏
     */
    boolean isFavorited(Long userId, Long goodsId);

    /**
     * 分页查询用户收藏（含商品快照，按收藏时间倒序）
     *
     * @param userId   用户ID
     * @param page     页码（从 1 开始）
     * @param pageSize 每页条数
     * @return 收藏分页结果
     */
    PageResult<FavoriteVO> pageByUser(Long userId, int page, int pageSize);
}
