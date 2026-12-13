package com.bookmarket.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 搜索历史实体类（对应数据表 search_history）
 *
 * <p>个人用户端搜索足迹：每用户每关键词一条（唯一约束），
 * 重复搜索只刷新时间；保留最近 10 条，搜索框可一键复用历史关键词。</p>
 *
 * @author book-market
 */
@Data
public class SearchHistory {

    /** 记录ID（主键自增） */
    private Long id;

    /** 用户ID */
    private Long userId;

    /** 搜索关键词 */
    private String keyword;

    /** 最近搜索时间 */
    private LocalDateTime searchTime;
}
