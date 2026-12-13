package com.bookmarket.service;

import com.bookmarket.entity.BookGoods;
import com.bookmarket.mapper.BookGoodsMapper;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * AI 图书索引服务（内存倒排索引 + 加权检索）
 *
 * <p>AI Agent 的检索底座：启动时全量构建、商品变更时增量维护的内存倒排索引。
 * 分词采用「英文单词 + 中文单字 + 中文二元组（bigram）」混合粒度，
 * 兼顾短词召回与长词精度；多字段加权（书名 &gt; 作者 &gt; 标签 &gt; 出版社 &gt; 描述）
 * + 热度加成，返回按相关性排序的图书列表，能力超越 SQL LIKE 单词模糊匹配。</p>
 *
 * @author book-market
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiBookIndexService {

    /** 商品 Mapper（索引数据源） */
    private final BookGoodsMapper goodsMapper;

    /** 倒排索引：token -> (商品ID -> 权重)；volatile 整体替换保证读一致 */
    private volatile Map<String, Map<Long, Double>> invertedIndex = new ConcurrentHashMap<>();

    /** 商品快照缓存：商品ID -> 商品（检索结果回填） */
    private volatile Map<Long, BookGoods> goodsCache = new ConcurrentHashMap<>();

    /* ==================== 字段权重（相关性排序依据） ==================== */

    /** 书名权重 */
    private static final double W_NAME = 3.0;
    /** 作者权重 */
    private static final double W_AUTHOR = 2.5;
    /** 标签权重 */
    private static final double W_TAGS = 2.0;
    /** 分类名权重 */
    private static final double W_CATEGORY = 1.5;
    /** 出版社权重 */
    private static final double W_PUBLISHER = 1.2;
    /** 描述权重 */
    private static final double W_DESC = 1.0;
    /** 成色描述权重 */
    private static final double W_CONDITION = 0.5;

    /**
     * 启动时全量构建索引（应用启动即就绪，首次检索零延迟）
     *
     * <p>数据库不可用时抛出带明确指引的异常，避免被 Spring 的
     * {@code UnsatisfiedDependencyException} 层层包裹，看不出真实原因。</p>
     */
    @PostConstruct
    public void rebuild() {
        long start = System.currentTimeMillis();
        Map<String, Map<Long, Double>> index = new ConcurrentHashMap<>();
        Map<Long, BookGoods> cache = new ConcurrentHashMap<>();
        try {
            for (BookGoods goods : goodsMapper.selectAllOnSale()) {
                cache.put(goods.getId(), goods);
                indexDocument(index, goods);
            }
        } catch (Exception e) {
            throw new IllegalStateException(
                    "AI 图书索引初始化失败：无法访问数据库。请确认 MySQL 已启动、"
                            + "账号密码正确（book-market/application-local.properties），"
                            + "或改用 H2 模式启动（--spring.profiles.active=h2）。"
                            + "原始错误：" + rootMessage(e), e);
        }
        this.invertedIndex = index;
        this.goodsCache = cache;
        log.info("AI 图书索引构建完成：{} 本在售图书，{} 个词条，耗时 {}ms",
                cache.size(), index.size(), System.currentTimeMillis() - start);
    }

    /**
     * 提取异常链最底层的可读原因（去掉 MyBatis/Spring 多层包装）
     *
     * @param e 原始异常
     * @return 根因描述
     */
    private static String rootMessage(Throwable e) {
        Throwable cur = e;
        while (cur.getCause() != null && cur.getCause() != cur) {
            cur = cur.getCause();
        }
        String msg = cur.getMessage();
        return (msg == null || msg.isBlank()) ? cur.getClass().getSimpleName() : msg;
    }

    /**
     * 增量索引单本图书（商品上架/更新时调用，保证检索实时性）
     *
     * @param goods 商品实体
     */
    public void index(BookGoods goods) {
        if (goods == null || goods.getId() == null) {
            return;
        }
        goodsCache.put(goods.getId(), goods);
        indexDocument(invertedIndex, goods);
    }

    /**
     * 商品下架/删除时移出索引
     *
     * @param goodsId 商品ID
     */
    public void remove(Long goodsId) {
        goodsCache.remove(goodsId);
        invertedIndex.values().forEach(posting -> posting.remove(goodsId));
    }

    /**
     * AI 检索：查询词分词后在倒排索引中加权打分，按相关性 + 热度排序
     *
     * @param query 查询语句（自然语言/关键词均可）
     * @param limit 返回条数上限
     * @return 相关性排序的图书列表
     */
    public List<BookGoods> search(String query, int limit) {
        List<String> tokens = tokenize(query);
        if (tokens.isEmpty()) {
            return List.of();
        }
        // 1. 倒排检索：命中商品累计加权得分
        Map<Long, Double> scores = new HashMap<>();
        for (String token : tokens) {
            Map<Long, Double> posting = invertedIndex.get(token);
            if (posting == null) {
                continue;
            }
            posting.forEach((goodsId, weight) -> scores.merge(goodsId, weight, Double::sum));
        }
        // 2. 热度加成（销量对数微调，冷门书不埋没）
        List<BookGoods> result = new ArrayList<>();
        for (Map.Entry<Long, Double> entry : scores.entrySet()) {
            BookGoods goods = goodsCache.get(entry.getKey());
            if (goods == null) {
                continue;
            }
            double hotBonus = Math.log1p(goods.getSales() == null ? 0 : goods.getSales()) * 0.05;
            result.add(goods);
            entry.setValue(entry.getValue() + hotBonus);
        }
        // 3. 按得分倒序截断
        result.sort(Comparator.comparingDouble((BookGoods g) -> -scores.get(g.getId())));
        return result.size() > limit ? result.subList(0, limit) : result;
    }

    /* ==================== 私有辅助方法 ==================== */

    /**
     * 将商品各字段按权重写入倒排索引
     *
     * @param index  倒排索引（就地更新）
     * @param goods  商品实体
     */
    private void indexDocument(Map<String, Map<Long, Double>> index, BookGoods goods) {
        addField(index, goods, goods.getName(), W_NAME);
        addField(index, goods, goods.getAuthor(), W_AUTHOR);
        addField(index, goods, goods.getTags(), W_TAGS);
        addField(index, goods, goods.getCategoryName(), W_CATEGORY);
        addField(index, goods, goods.getPublisher(), W_PUBLISHER);
        addField(index, goods, goods.getDescription(), W_DESC);
        addField(index, goods, goods.getConditionDesc(), W_CONDITION);
    }

    /**
     * 单字段分词并累加权重到索引
     *
     * @param index   倒排索引
     * @param goods   商品实体
     * @param text    字段文本
     * @param weight  字段权重
     */
    private void addField(Map<String, Map<Long, Double>> index, BookGoods goods, String text, double weight) {
        for (String token : tokenize(text)) {
            index.computeIfAbsent(token, k -> new ConcurrentHashMap<>())
                    .merge(goods.getId(), weight, Double::sum);
        }
    }

    /**
     * 混合粒度分词：英文/数字单词 + 中文单字 + 中文二元组（bigram）
     *
     * <p>bigram 使「计算机」「数据结构」等中文词无需词典即可高精度命中；
     * 单字保证零散查询的召回率。</p>
     *
     * @param text 原始文本
     * @return token 列表
     */
    static List<String> tokenize(String text) {
        List<String> tokens = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return tokens;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        StringBuilder latin = new StringBuilder();
        int i = 0;
        while (i < lower.length()) {
            int cp = lower.codePointAt(i);
            // 英文/数字：连续段作为一个单词 token
            if (cp < 128 && Character.isLetterOrDigit(cp)) {
                latin.append((char) cp);
                i++;
                continue;
            }
            if (latin.length() > 0) {
                tokens.add(latin.toString());
                latin.setLength(0);
            }
            if (Character.isIdeographic(cp)) {
                String ch = new String(Character.toChars(cp));
                i += ch.length();
                tokens.add(ch);                       // 单字（召回保障）
                if (i < lower.length()) {
                    int next = lower.codePointAt(i);
                    if (Character.isIdeographic(next)) {
                        // 与下一字组成二元组（精度保障），不消费下一字
                        tokens.add(ch + new String(Character.toChars(next)));
                    }
                }
            } else {
                i += Character.charCount(cp);
            }
        }
        if (latin.length() > 0) {
            tokens.add(latin.toString());
        }
        return tokens;
    }
}
