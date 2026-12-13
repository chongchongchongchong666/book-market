package com.bookmarket.dto;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 商品检索参数对象（DTO）
 *
 * <p>支撑二手书场景定制化检索：成色等级筛选、自定义价格区间、
 * 分类精准检索、多字段排序与分页展示。</p>
 *
 * @author book-market
 */
@Data
public class GoodsSearchParam {

    /** 关键字（匹配书名/作者/出版社） */
    private String keyword;

    /** 分类ID（精准分类检索） */
    private Long categoryId;

    /** 成色等级筛选（NEW/LIKE_NEW/GOOD/FAIR） */
    private String conditionGrade;

    /** 价格区间下限（元） */
    private BigDecimal minPrice;

    /** 价格区间上限（元） */
    private BigDecimal maxPrice;

    /** 排序方式：default综合 / price_asc价格升序 / price_desc价格降序 / sales销量 / newest最新 */
    private String sort = "default";

    /** 页码（从 1 开始） */
    private Integer page = 1;

    /** 每页大小（默认 8，最大 50） */
    private Integer pageSize = 8;

    /**
     * 页码上限：防止 page 过大导致 (page-1)*pageSize 整数溢出为负数，
     * 进而使 MySQL 收到负 LIMIT 报错（表现为 500）。1 万页足以覆盖真实检索深度。
     */
    private static final int MAX_PAGE = 10000;

    /**
     * 计算分页偏移量（Mapper 查询 LIMIT 使用，标准 getter 命名以兼容 MyBatis OGNL 解析）
     *
     * <p>页码上限保护：page 无上限时 (p-1)*size 会整数溢出为负数，
     * MySQL 收到负 LIMIT 直接报错 → 500。clamp 到 MAX_PAGE 消除该路径。</p>
     *
     * @return 偏移量
     */
    public int getOffset() {
        int p = page == null || page < 1 ? 1 : Math.min(page, MAX_PAGE);
        return (p - 1) * getSafePageSize();
    }

    /**
     * 获取分页查询的每页大小（Mapper 查询 LIMIT 使用）
     *
     * @return 每页大小
     */
    public int getLimit() {
        return getSafePageSize();
    }

    /**
     * 获取安全的每页大小（限制 1~50）
     *
     * @return 每页大小
     */
    public int getSafePageSize() {
        if (pageSize == null || pageSize < 1) {
            return 8;
        }
        return Math.min(pageSize, 50);
    }
}
