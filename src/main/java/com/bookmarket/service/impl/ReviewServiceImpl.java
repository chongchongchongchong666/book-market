package com.bookmarket.service.impl;

import com.bookmarket.dto.ReviewForm;
import com.bookmarket.entity.BookReview;
import com.bookmarket.entity.User;
import com.bookmarket.exception.BizException;
import com.bookmarket.mapper.BookReviewMapper;
import com.bookmarket.service.GoodsService;
import com.bookmarket.service.ReviewService;
import com.bookmarket.util.PageResult;
import com.bookmarket.vo.ReviewStatsVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * 书评业务层实现类（拓展功能：书评与评分）
 *
 * @author book-market
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReviewServiceImpl implements ReviewService {

    /** 书评 Mapper */
    private final BookReviewMapper reviewMapper;

    /** 商品业务层（商品存在性校验复用） */
    private final GoodsService goodsService;

    /**
     * 发表书评
     *
     * @param form 书评表单
     * @param user 评价人
     * @return 书评ID
     */
    @Override
    public Long add(ReviewForm form, User user) {
        // 1. 商品存在性校验（复用商品详情查询，不存在抛 404）
        goodsService.getDetail(form.getGoodsId());
        // 2. 防重复评价：同一用户对同一商品仅可评价一次
        BookReview exist = reviewMapper.selectByGoodsIdAndUserId(form.getGoodsId(), user.getId());
        if (exist != null) {
            throw new BizException(400, "您已评价过本书，每本书每人限评一次");
        }
        // 3. 组装书评（昵称取发布时刻快照）
        BookReview review = new BookReview();
        review.setGoodsId(form.getGoodsId());
        review.setUserId(user.getId());
        review.setNickname(user.getNickname() != null ? user.getNickname() : user.getUsername());
        review.setRating(form.getRating());
        review.setContent(form.getContent());
        // 4. 持久化
        reviewMapper.insert(review);
        log.info("书评发表成功：goodsId={}, userId={}, rating={}", form.getGoodsId(), user.getId(), form.getRating());
        return review.getId();
    }

    /**
     * 分页查询商品书评
     *
     * @param goodsId  商品ID
     * @param page     页码
     * @param pageSize 每页大小
     * @return 分页结果
     */
    @Override
    public PageResult<BookReview> pageByGoods(Long goodsId, int page, int pageSize) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(pageSize, 1), 50);
        long total = reviewMapper.countByGoodsId(goodsId);
        List<BookReview> list = reviewMapper.selectPage(goodsId, (safePage - 1) * safeSize, safeSize);
        return new PageResult<>(safePage, safeSize, total, list);
    }

    /**
     * 商品评分统计（数据库聚合 AVG + COUNT）
     *
     * @param goodsId 商品ID
     * @return 评分统计
     */
    @Override
    public ReviewStatsVO stats(Long goodsId) {
        long count = reviewMapper.countByGoodsId(goodsId);
        Double avg = reviewMapper.selectAvgRating(goodsId);
        // 平均分保留 1 位小数（四舍五入），无评价时为 0
        BigDecimal avgRounded = avg == null
                ? BigDecimal.ZERO
                : BigDecimal.valueOf(avg).setScale(1, RoundingMode.HALF_UP);
        return new ReviewStatsVO(avgRounded.doubleValue(), count);
    }

    /**
     * 查询用户是否已评价过该商品
     *
     * @param goodsId 商品ID
     * @param userId  用户ID
     * @return true 已评价
     */
    @Override
    public boolean hasReviewed(Long goodsId, Long userId) {
        return reviewMapper.selectByGoodsIdAndUserId(goodsId, userId) != null;
    }
}
