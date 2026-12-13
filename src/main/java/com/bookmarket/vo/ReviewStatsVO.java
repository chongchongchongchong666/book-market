package com.bookmarket.vo;

import lombok.Data;

/**
 * 书评统计展示对象（VO）
 *
 * <p>聚合展示商品的平均评分与评价总数，供商品详情页书评区头部展示。</p>
 *
 * @author book-market
 */
@Data
public class ReviewStatsVO {

    /** 平均评分（1~5，保留 1 位小数；无评价时为 0） */
    private Double avgRating;

    /** 评价总数 */
    private Long count;

    /**
     * 构造书评统计
     *
     * @param avgRating 平均评分
     * @param count     评价总数
     */
    public ReviewStatsVO(Double avgRating, Long count) {
        this.avgRating = avgRating == null ? 0.0 : avgRating;
        this.count = count == null ? 0L : count;
    }
}
