package com.bookmarket.service.impl;

import com.bookmarket.entity.BookCategory;
import com.bookmarket.mapper.BookCategoryMapper;
import com.bookmarket.service.BookCategoryFacade;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 书籍分类业务门面实现类
 *
 * @author book-market
 */
@Service
@RequiredArgsConstructor
public class BookCategoryFacadeImpl implements BookCategoryFacade {

    /** 分类 Mapper（构造器注入） */
    private final BookCategoryMapper categoryMapper;

    /**
     * 查询全部分类（热点只读数据：命中声明式缓存，首页/检索页共享，降低数据库压力）
     *
     * @return 分类列表
     */
    @Override
    @Cacheable(cacheNames = "categories", key = "'all'")
    public List<BookCategory> listAll() {
        return categoryMapper.selectAll();
    }
}
