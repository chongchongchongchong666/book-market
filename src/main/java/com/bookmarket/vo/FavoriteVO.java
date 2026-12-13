package com.bookmarket.vo;

import com.bookmarket.entity.BookGoods;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 收藏夹视图对象（收藏记录 + 商品快照信息）
 *
 * <p>收藏夹列表项展示用：商品可能已被下架/删除，goods 为 null 时页面显示「商品已失效」占位。</p>
 *
 * @author book-market
 */
@Data
public class FavoriteVO {

    /** 收藏ID（取消收藏用） */
    private Long favoriteId;

    /** 商品ID */
    private Long goodsId;

    /** 收藏时间 */
    private LocalDateTime favoriteTime;

    /** 商品信息（已删除/下架为 null） */
    private BookGoods goods;
}
