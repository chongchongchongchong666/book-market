package com.bookmarket.entity;

import lombok.Data;

/**
 * 书籍分类实体类（对应数据表 book_category）
 *
 * @author book-market
 */
@Data
public class BookCategory {

    /** 分类ID（主键自增） */
    private Long id;

    /** 分类名称（如：文学小说、计算机技术） */
    private String name;

    /** 排序号（越大越靠前） */
    private Integer sort;
}
