package com.bookmarket.service;

import com.bookmarket.entity.BookGoods;
import org.springframework.stereotype.Service;

/**
 * AI 图书评价服务（客观书评生成引擎）
 *
 * <p>基于图书多维客观数据（分类定位 / 价格 / 销量 / 库存 / 成色 / 描述）
 * 生成简短、客观、非绝对化的评价文案。当前为可插拔的规则引擎实现，
 * 如需接入大语言模型（LLM），替换本类的 generateReview 内部实现即可，
 * 对话 Agent 与详情页调用方无需改动（依赖倒置预留扩展点）。</p>
 *
 * @author book-market
 */
@Service
public class AiBookReviewService {

    /**
     * 生成图书客观评价（多段式：定位 → 数据 → 人群建议 → 成色提示）
     *
     * @param goods 商品实体
     * @return 客观评价文案
     */
    public String generateReview(BookGoods goods) {
        StringBuilder sb = new StringBuilder();
        // 1. 定位句：分类 + 标签主题
        sb.append("【定位】").append(locationLine(goods)).append('\n');
        // 2. 数据句：价格 / 销量 / 库存的客观陈述
        sb.append("【市场表现】").append(marketLine(goods)).append('\n');
        // 3. 人群建议：按分类给出适用人群提示
        sb.append("【适合人群】").append(audienceLine(goods)).append('\n');
        // 4. 成色/版本提示（二手书客观提醒）
        sb.append("【入手提示】").append(tipLine(goods));
        return sb.toString();
    }

    /**
     * 定位句：分类与主题标签组合
     *
     * @param goods 商品实体
     * @return 定位描述
     */
    private String locationLine(BookGoods goods) {
        String category = goods.getCategoryName() != null ? goods.getCategoryName() : "综合类";
        String tags = goods.getTags() != null && !goods.getTags().isBlank()
                ? "，主题标签：" + goods.getTags() : "";
        String author = goods.getAuthor() != null ? "，作者 " + goods.getAuthor() : "";
        return "《" + goods.getName() + "》属于" + category + "类图书" + author + tags + "。";
    }

    /**
     * 市场表现句：价格 / 销量 / 库存的客观数据陈述
     *
     * @param goods 商品实体
     * @return 市场表现描述
     */
    private String marketLine(BookGoods goods) {
        double price = goods.getPrice() == null ? 0 : goods.getPrice().doubleValue();
        int sales = goods.getSales() == null ? 0 : goods.getSales();
        int stock = goods.getStock() == null ? 0 : goods.getStock();
        String priceLevel = price <= 15 ? "定价亲民" : price <= 40 ? "定价适中" : "定价偏高";
        String salesLevel = sales >= 30 ? "较受欢迎（累计售出 " + sales + " 本）"
                : sales > 0 ? "有一定读者基础（售出 " + sales + " 本）" : "新上架，暂无成交记录";
        String stockLevel = stock <= 3 ? "库存紧张，" : "库存充足，";
        return String.format("%s（¥%.2f），%s；%s建议按需下单。", priceLevel, price, salesLevel, stockLevel);
    }

    /**
     * 适合人群句：按分类给出客观的适用建议
     *
     * @param goods 商品实体
     * @return 人群建议
     */
    private String audienceLine(BookGoods goods) {
        String category = goods.getCategoryName() == null ? "" : goods.getCategoryName();
        String desc = goods.getDescription() != null && !goods.getDescription().isBlank()
                ? "商品描述提及：" + goods.getDescription() + "。" : "";
        String base = switch (category) {
            case "计算机技术" -> "适合计算机相关专业学生、备考或自学技术的读者。";
            case "教材教辅" -> "适合作为课程教材或考试复习用书，建议先核对版次与课程要求。";
            case "外语学习" -> "适合语言学习者作为练习或补充读物。";
            case "文学小说" -> "适合作为课外阅读或休闲阅读。";
            case "经管励志" -> "适合对经济管理、职业发展感兴趣的读者。";
            case "社科人文" -> "适合人文社科爱好者拓展视野。";
            default -> "可先通过「在线试读」浏览前 20 页内容，确认符合预期后再下单。";
        };
        return base + desc;
    }

    /**
     * 入手提示句：二手成色客观提醒
     *
     * @param goods 商品实体
     * @return 成色/购买提示
     */
    private String tipLine(BookGoods goods) {
        String grade = goods.getConditionGradeName() != null ? goods.getConditionGradeName() : "未知成色";
        String cond = goods.getConditionDesc() != null ? "（" + goods.getConditionDesc() + "）" : "";
        String saleRule = goods.getSaleRule() != null && !goods.getSaleRule().isBlank()
                ? " 交易规则：" + goods.getSaleRule() + "。" : "";
        return "成色为" + grade + cond + "，二手图书请以实物描述为准；平台提供在线试读，购买前建议先试读确认。" + saleRule;
    }
}
