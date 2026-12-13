package com.bookmarket.service;

import com.bookmarket.entity.BookCategory;

import java.util.List;

/**
 * 书籍分类业务门面接口
 *
 * <p>提供分类列表查询，供首页/检索页/商品管理页的分类下拉框使用。</p>
 *
 * @author book-market
 */
public interface BookCategoryFacade {

    /**
     * 查询全部分类
     *
     * @return 分类列表
     */
    List<BookCategory> listAll();
}
