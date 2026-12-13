package com.bookmarket.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 浏览历史实体类（对应数据表 browse_history）
 *
 * <p>个人用户端浏览足迹：每用户每商品一条（唯一约束），
 * 重复浏览只刷新最近浏览时间并保持列表按时间倒序。</p>
 *
 * @author book-market
 */
@Data
public class BrowseHistory {

    /** 记录ID（主键自增） */
    private Long id;

    /** 用户ID */
    private Long userId;

    /** 商品ID */
    private Long goodsId;

    /** 最近浏览时间 */
    private LocalDateTime browseTime;
}
