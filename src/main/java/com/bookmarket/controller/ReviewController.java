package com.bookmarket.controller;

import com.bookmarket.dto.ReviewForm;
import com.bookmarket.entity.BookReview;
import com.bookmarket.entity.User;
import com.bookmarket.exception.BizException;
import com.bookmarket.interceptor.LoginInterceptor;
import com.bookmarket.service.ReviewService;
import com.bookmarket.util.PageResult;
import com.bookmarket.util.Result;
import com.bookmarket.vo.ReviewStatsVO;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.Map;

/**
 * 书评控制器（拓展功能：书评与评分）
 *
 * <p>发表书评需登录；书评列表与评分统计公开访问。</p>
 *
 * @author book-market
 */
@Controller
@RequiredArgsConstructor
public class ReviewController {

    /** 书评业务层 */
    private final ReviewService reviewService;

    /**
     * 发表书评接口（JSON，需登录）：@Valid 触发 ReviewForm 校验
     *
     * @param form    书评表单
     * @param session 会话对象
     * @return 统一响应（返回书评ID）
     */
    @PostMapping("/review/add")
    @ResponseBody
    public Result<Map<String, Long>> add(@Valid @RequestBody ReviewForm form, HttpSession session) {
        User user = currentUser(session);
        Long reviewId = reviewService.add(form, user);
        return Result.success("评价成功，感谢您的分享", Map.of("reviewId", reviewId));
    }

    /**
     * 书评分页查询接口（JSON，公开）
     *
     * @param goodsId 商品ID
     * @param page    页码
     * @return 书评分页结果
     */
    @GetMapping("/review/api/list")
    @ResponseBody
    public Result<PageResult<BookReview>> list(@RequestParam("goodsId") Long goodsId,
                                               @RequestParam(value = "page", defaultValue = "1") int page) {
        return Result.success(reviewService.pageByGoods(goodsId, page, 10));
    }

    /**
     * 书评统计接口（JSON，公开）：平均分 + 评价总数
     *
     * @param goodsId 商品ID
     * @return 评分统计
     */
    @GetMapping("/review/api/stats")
    @ResponseBody
    public Result<ReviewStatsVO> stats(@RequestParam("goodsId") Long goodsId) {
        return Result.success(reviewService.stats(goodsId));
    }

    /**
     * 当前用户是否已评价接口（JSON，公开；userId 可为空表示未登录）
     *
     * @param goodsId 商品ID
     * @param session 会话对象
     * @return 是否已评价
     */
    @GetMapping("/review/api/has-reviewed")
    @ResponseBody
    public Result<Map<String, Boolean>> hasReviewed(@RequestParam("goodsId") Long goodsId, HttpSession session) {
        User user = (User) session.getAttribute(LoginInterceptor.SESSION_USER_KEY);
        boolean reviewed = user != null && reviewService.hasReviewed(goodsId, user.getId());
        return Result.success(Map.of("reviewed", reviewed));
    }

    /* ==================== 私有辅助方法 ==================== */

    /**
     * 从 Session 获取当前登录用户（未登录抛 401）
     *
     * @param session 会话对象
     * @return 当前用户
     */
    private User currentUser(HttpSession session) {
        User user = (User) session.getAttribute(LoginInterceptor.SESSION_USER_KEY);
        if (user == null) {
            throw new BizException(401, "请先登录后再评价");
        }
        return user;
    }
}
