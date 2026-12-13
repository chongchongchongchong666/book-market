package com.bookmarket.service;

import com.bookmarket.dto.ReviewForm;
import com.bookmarket.entity.BookReview;
import com.bookmarket.entity.User;
import com.bookmarket.util.PageResult;
import com.bookmarket.vo.ReviewStatsVO;

/**
 * 书评业务层接口（拓展功能：书评与评分）
 *
 * <p>核心规则：每本书每人限评一次（唯一约束 + 业务预检双重保护）；
 * 评分 1~5 星，评分统计由数据库聚合计算。</p>
 *
 * @author book-market
 */
public interface ReviewService {

    /**
     * 发表书评
     *
     * <p>业务规则：商品必须存在；同一用户对同一商品仅可评价一次。</p>
     *
     * @param form 书评表单（已通过 @Valid 校验）
     * @param user 评价人
     * @return 书评ID
     */
    Long add(ReviewForm form, User user);

    /**
     * 分页查询商品书评（按发布时间倒序）
     *
     * @param goodsId  商品ID
     * @param page     页码
     * @param pageSize 每页大小
     * @return 分页结果
     */
    PageResult<BookReview> pageByGoods(Long goodsId, int page, int pageSize);

    /**
     * 商品评分统计（平均分 + 评价总数）
     *
     * @param goodsId 商品ID
     * @return 评分统计
     */
    ReviewStatsVO stats(Long goodsId);

    /**
     * 查询用户是否已评价过该商品（页面控制评价入口展示）
     *
     * @param goodsId 商品ID
     * @param userId  用户ID
     * @return true 已评价
     */
    boolean hasReviewed(Long goodsId, Long userId);
}
