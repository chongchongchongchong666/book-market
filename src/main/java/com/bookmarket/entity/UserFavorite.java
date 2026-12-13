package com.bookmarket.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 商品收藏实体类（对应数据表 user_favorite）
 *
 * <p>个人用户端收藏夹：每用户每商品一条（唯一约束防重复收藏），
 * 支持收藏/取消收藏切换与收藏列表分页查询。</p>
 *
 * @author book-market
 */
@Data
public class UserFavorite {

    /** 收藏ID（主键自增） */
    private Long id;

    /** 用户ID */
    private Long userId;

    /** 商品ID */
    private Long goodsId;

    /** 收藏时间 */
    private LocalDateTime createTime;
}
