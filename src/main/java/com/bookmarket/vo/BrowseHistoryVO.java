package com.bookmarket.vo;

import com.bookmarket.entity.BookGoods;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 浏览历史视图对象（浏览记录 + 商品快照信息）
 *
 * <p>浏览历史列表项展示用：商品可能已被下架/删除，goods 为 null 时页面显示「商品已失效」占位。</p>
 *
 * @author book-market
 */
@Data
public class BrowseHistoryVO {

    /** 商品ID */
    private Long goodsId;

    /** 最近浏览时间 */
    private LocalDateTime browseTime;

    /** 商品信息（已删除/下架为 null） */
    private BookGoods goods;
}
