package com.bookmarket.util;

import lombok.Data;

import java.util.List;

/**
 * 分页结果封装类
 *
 * <p>封装分页查询的「记录列表 + 总条数 + 当前页 + 每页大小」，
 * 支撑商品检索的分页展示需求。</p>
 *
 * @param <T> 记录类型
 * @author book-market
 */
@Data
public class PageResult<T> {

    /** 当前页码（从 1 开始） */
    private long page;

    /** 每页大小 */
    private long pageSize;

    /** 总记录数 */
    private long total;

    /** 总页数 */
    private long totalPages;

    /** 当前页数据列表 */
    private List<T> list;

    /**
     * 构造分页结果（自动计算总页数）
     *
     * @param page     当前页码
     * @param pageSize 每页大小
     * @param total    总记录数
     * @param list     当前页数据
     */
    public PageResult(long page, long pageSize, long total, List<T> list) {
        this.page = page;
        this.pageSize = pageSize;
        this.total = total;
        this.list = list;
        // 计算总页数（向上取整，至少为 1）
        this.totalPages = pageSize > 0 ? (total + pageSize - 1) / pageSize : 1;
    }
}
