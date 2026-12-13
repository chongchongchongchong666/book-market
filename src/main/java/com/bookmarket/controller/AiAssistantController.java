package com.bookmarket.controller;

import com.bookmarket.entity.BookGoods;
import com.bookmarket.exception.BizException;
import com.bookmarket.service.AiAssistantService;
import com.bookmarket.service.AiBookIndexService;
import com.bookmarket.service.AiBookReviewService;
import com.bookmarket.service.GoodsService;
import com.bookmarket.util.Result;
import com.bookmarket.vo.AiChatReply;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * AI 助手接口控制器
 *
 * <p>对外暴露三类 AI 能力（前后端分离 JSON 接口）：
 * 对话（导航/找书/评价意图路由）、图书客观评价、图书索引检索。
 * 路由 /api/ai/** 公开访问（导航与检索无需登录，降低使用门槛）。</p>
 *
 * @author book-market
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/ai")
public class AiAssistantController {

    /** AI 对话助手服务 */
    private final AiAssistantService assistantService;

    /** AI 图书评价服务 */
    private final AiBookReviewService reviewService;

    /** AI 图书索引服务 */
    private final AiBookIndexService indexService;

    /** 商品业务层（详情查询） */
    private final GoodsService goodsService;

    /** 对话消息最大长度（字符） */
    private static final int MAX_MESSAGE_LENGTH = 200;

    /** 检索关键词最大长度（字符） */
    private static final int MAX_KEYWORD_LENGTH = 100;

    /**
     * 对话接口：AI Agent 统一入口（意图路由：导航/找书/评价）
     *
     * @param params 请求体（message=用户输入）
     * @return 结构化对话回复
     */
    @PostMapping("/chat")
    public Result<AiChatReply> chat(@RequestBody Map<String, String> params) {
        String message = params.get("message");
        if (message == null || message.isBlank()) {
            throw new BizException(400, "请输入要咨询的内容");
        }
        // 公开接口入参长度上限（防超长文本拖慢本地倒排索引检索）
        if (message.trim().length() > MAX_MESSAGE_LENGTH) {
            throw new BizException(400, "咨询内容过长，请控制在 " + MAX_MESSAGE_LENGTH + " 字以内");
        }
        return Result.success(assistantService.chat(message.trim()));
    }

    /**
     * 图书客观评价接口（详情页/任意场景可复用）
     *
     * @param goodsId 商品ID
     * @return 客观评价文案
     */
    @GetMapping("/review/{goodsId}")
    public Result<Map<String, String>> review(@PathVariable("goodsId") Long goodsId) {
        BookGoods goods = goodsService.getDetail(goodsId);
        return Result.success(Map.of("review", reviewService.generateReview(goods)));
    }

    /**
     * 图书索引检索接口（AI 检索 Agent 的直接调用入口）
     *
     * @param keyword 查询关键词/自然语言
     * @param limit   返回条数（默认 8）
     * @return 相关性排序的图书列表
     */
    @GetMapping("/search")
    public Result<List<BookGoods>> search(@RequestParam("keyword") String keyword,
                                          @RequestParam(value = "limit", defaultValue = "8") int limit) {
        if (keyword == null || keyword.isBlank()) {
            throw new BizException(400, "请输入检索关键词");
        }
        if (keyword.trim().length() > MAX_KEYWORD_LENGTH) {
            throw new BizException(400, "检索关键词过长，请控制在 " + MAX_KEYWORD_LENGTH + " 字以内");
        }
        return Result.success(indexService.search(keyword.trim(), Math.min(20, Math.max(1, limit))));
    }
}
