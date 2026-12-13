package com.bookmarket.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 书评实体类（对应数据表 book_review）
 *
 * <p>拓展功能「书评与评分」：用户对二手书发表文字评价与 1~5 星评分。
 * (goods_id, user_id) 唯一约束保证每本书每人只能评价一次。</p>
 *
 * @author book-market
 */
@Data
public class BookReview {

    /** 书评ID（主键自增） */
    private Long id;

    /** 商品ID（被评价的二手书） */
    private Long goodsId;

    /** 评价人ID */
    private Long userId;

    /** 评价人昵称（发布时刻快照） */
    private String nickname;

    /** 评分：1~5 星 */
    private Integer rating;

    /** 评价内容：5~500 字 */
    private String content;

    /** 发布时间 */
    private LocalDateTime createTime;
}
