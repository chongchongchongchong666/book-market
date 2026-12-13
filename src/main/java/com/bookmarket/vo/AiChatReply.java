package com.bookmarket.vo;

import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * AI 助手对话回复 VO
 *
 * <p>统一承载对话 Agent 的三类响应载荷：
 * 导航链接（网页导航 Agent）、图书卡片（检索/索引 Agent）、
 * 评价文本（图书评价 Agent），前端按 type 渲染对应样式。</p>
 *
 * @author book-market
 */
@Data
public class AiChatReply {

    /** 回复类型：NAV 导航 / SEARCH 找书 / REVIEW 书评 / HELP 帮助 */
    private String type;

    /** 回复正文（自然语言） */
    private String text;

    /** 图书卡片列表（[{id,name,author,price,sales,coverImage}]） */
    private List<Map<String, Object>> goods;

    /** 导航链接列表（[{label,url}]） */
    private List<Map<String, String>> links;

    /**
     * 构造回复（纯文本）
     *
     * @param type 回复类型
     * @param text 回复正文
     * @return 回复对象
     */
    public static AiChatReply of(String type, String text) {
        AiChatReply reply = new AiChatReply();
        reply.setType(type);
        reply.setText(text);
        return reply;
    }
}
