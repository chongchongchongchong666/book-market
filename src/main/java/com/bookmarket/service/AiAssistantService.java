package com.bookmarket.service;

import com.bookmarket.entity.BookGoods;
import com.bookmarket.vo.AiChatReply;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AI 对话助手服务（多能力对话 Agent）
 *
 * <p>统一的对话入口，按意图路由到三类子能力：</p>
 * <ul>
 *   <li><b>网页导航 Agent</b>：识别「打开/进入/去哪里」等导航意图，返回站内导航链接；</li>
 *   <li><b>图书检索 Agent</b>：识别「找书/推荐/有没有」等检索意图，走
 *       {@link AiBookIndexService} 倒排索引语义检索返回图书卡片；</li>
 *   <li><b>图书评价 Agent</b>：识别「评价/怎么样/值不值」等评价意图，定位图书后调用
 *       {@link AiBookReviewService} 生成客观书评。</li>
 * </ul>
 *
 * @author book-market
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiAssistantService {

    /** AI 图书索引服务（检索底座） */
    private final AiBookIndexService indexService;

    /** AI 图书评价服务（书评生成） */
    private final AiBookReviewService reviewService;

    /** 识别到"评价"意图的关键词 */
    private static final String[] REVIEW_KEYWORDS = {"评价", "书评", "怎么样", "值不值", "好不好", "值得买", "点评"};

    /** 识别到"导航"意图的关键词 */
    private static final String[] NAV_KEYWORDS = {"打开", "进入", "跳转", "去哪里", "在哪", "页面", "后台", "入口", "去"};

    /**
     * 对话主入口：意图识别 -> 路由到导航/检索/评价子能力
     *
     * @param message 用户输入
     * @return 结构化对话回复（文本 + 图书卡片 + 导航链接）
     */
    public AiChatReply chat(String message) {
        String text = message == null ? "" : message.trim();
        if (text.isEmpty()) {
            return helpReply("请问需要什么帮助？可以直接说想找什么书，或让我帮你打开某个页面。");
        }
        // 1. 评价意图优先（通常提到具体书名，先定位图书再评价）
        if (containsAny(text, REVIEW_KEYWORDS)) {
            return reviewFlow(text);
        }
        // 2. 导航意图
        if (containsAny(text, NAV_KEYWORDS)) {
            return navFlow(text);
        }
        // 3. 其余按检索意图处理（找书/推荐/关键词）
        return searchFlow(text);
    }

    /**
     * 评价意图流程：先索引定位图书，再生成客观评价
     *
     * @param text 用户输入
     * @return 评价回复
     */
    private AiChatReply reviewFlow(String text) {
        List<BookGoods> hits = indexService.search(text, 1);
        if (hits.isEmpty()) {
            return AiChatReply.of("HELP",
                    "没有找到与「" + text + "」匹配的图书，无法生成评价。可以先告诉我书名，比如「评价一下《活着》」。");
        }
        BookGoods book = hits.get(0);
        AiChatReply reply = AiChatReply.of("REVIEW",
                "这是我对《" + book.getName() + "》的客观评价：\n" + reviewService.generateReview(book));
        reply.setGoods(List.of(cardOf(book)));
        return reply;
    }

    /**
     * 导航意图流程：匹配站内页面并返回导航链接
     *
     * @param text 用户输入
     * @return 导航回复
     */
    private AiChatReply navFlow(String text) {
        List<Map<String, String>> links = new ArrayList<>();
        if (containsAny(text, new String[]{"后台", "商家", "工作台", "入库", "上架", "导入"})) {
            links.add(link("商家工作台", "/merchant"));
            links.add(link("PDF 导入上架", "/merchant/import"));
        }
        if (containsAny(text, new String[]{"购物车", "结算"})) {
            links.add(link("购物车", "/cart"));
        }
        if (containsAny(text, new String[]{"订单"})) {
            links.add(link("我的订单", "/order/list"));
        }
        if (containsAny(text, new String[]{"首页", "主页"})) {
            links.add(link("回到首页", "/"));
        }
        if (containsAny(text, new String[]{"商品", "书", "逛逛", "列表"})) {
            links.add(link("全部商品", "/goods/list"));
        }
        if (links.isEmpty()) {
            return helpReply("可以帮你快速打开站内页面，试试说「打开商家后台」「去购物车」「看看全部商品」。");
        }
        AiChatReply reply = AiChatReply.of("NAV", "好的，为你找到以下入口，点击即可前往：");
        reply.setLinks(links);
        return reply;
    }

    /**
     * 检索意图流程：倒排索引语义检索返回图书卡片
     *
     * @param text 用户输入
     * @return 找书回复
     */
    private AiChatReply searchFlow(String text) {
        List<BookGoods> hits = indexService.search(text, 5);
        if (hits.isEmpty()) {
            return AiChatReply.of("HELP",
                    "暂时没有找到与「" + text + "」相关的图书。可以换个关键词（如「计算机」「考研」），或到「全部商品」页浏览。");
        }
        List<Map<String, Object>> cards = new ArrayList<>();
        for (BookGoods book : hits) {
            cards.add(cardOf(book));
        }
        AiChatReply reply = AiChatReply.of("SEARCH",
                "为你找到 " + hits.size() + " 本相关图书（按相关性排序）：");
        reply.setGoods(cards);
        return reply;
    }

    /**
     * 帮助回复（兜底引导）
     *
     * @param text 引导语
     * @return 帮助回复
     */
    private AiChatReply helpReply(String text) {
        AiChatReply reply = AiChatReply.of("HELP", text);
        reply.setLinks(List.of(
                link("全部商品", "/goods/list"),
                link("PDF 导入上架", "/merchant/import"),
                link("我的订单", "/order/list")));
        return reply;
    }

    /* ==================== 私有辅助方法 ==================== */

    /**
     * 判断文本是否包含任一关键词
     *
     * @param text     文本
     * @param keywords 关键词数组
     * @return 是否命中
     */
    private boolean containsAny(String text, String[] keywords) {
        for (String keyword : keywords) {
            if (text.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 商品 -> 对话卡片（精简字段，降低传输体积）
     *
     * @param goods 商品实体
     * @return 卡片 Map
     */
    private Map<String, Object> cardOf(BookGoods goods) {
        Map<String, Object> card = new LinkedHashMap<>();
        card.put("id", goods.getId());
        card.put("name", goods.getName());
        card.put("author", goods.getAuthor());
        card.put("price", goods.getPrice());
        card.put("sales", goods.getSales());
        card.put("coverImage", goods.getCoverImage());
        card.put("url", "/goods/" + goods.getId());
        return card;
    }

    /**
     * 导航链接构造
     *
     * @param label 链接文案
     * @param url   链接地址
     * @return 链接 Map
     */
    private Map<String, String> link(String label, String url) {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("label", label);
        map.put("url", url);
        return map;
    }
}
