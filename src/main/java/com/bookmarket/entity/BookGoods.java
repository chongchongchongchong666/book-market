package com.bookmarket.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 二手书商品实体类（对应数据表 book_goods）
 *
 * <p>覆盖商品管理必填字段：商品名称、作者、出版社、价格、成色等级、
 * 成色描述、封面图片、分类、库存、上下架状态。</p>
 *
 * @author book-market
 */
@Data
public class BookGoods {

    /** 商品ID（主键自增） */
    private Long id;

    /** 商品名称（书名） */
    private String name;

    /** 作者 */
    private String author;

    /** 出版社 */
    private String publisher;

    /** 售价（下单金额的唯一计算基准，后端计算） */
    private BigDecimal price;

    /** 成色等级：NEW全新 / LIKE_NEW九成新 / GOOD八成新 / FAIR七成新及以下 */
    private String conditionGrade;

    /** 成色描述（划线、笔记、破损情况说明） */
    private String conditionDesc;

    /** 封面图片地址 */
    private String coverImage;

    /** 所属分类ID */
    private Long categoryId;

    /** 库存数量（下单时条件扣减防超卖） */
    private Integer stock;

    /** 销量 */
    private Integer sales;

    /** 上下架状态：1上架 0下架 */
    private Integer status;

    /** 商品详细描述 */
    private String description;

    /** 商品标签（逗号分隔，PDF 导入上架编辑用） */
    private String tags;

    /** 销售规则说明（如电子书虚拟发货 / 仅在线试读） */
    private String saleRule;

    /** ISBN 图书标准书号（统计报表展示） */
    private String isbn;

    /** 归属商家ID（录入人，实现商家间数据隔离） */
    private Long merchantId;

    /** 逻辑删除标记：0否 1是 */
    private Integer isDeleted;

    /** 入库时间 */
    private LocalDateTime createTime;

    /** 更新时间 */
    private LocalDateTime updateTime;

    /* ==================== 非持久化辅助字段（联表展示用） ==================== */

    /** 分类名称（联表查询填充） */
    private String categoryName;

    /** 商家昵称（联表查询填充） */
    private String merchantName;

    /**
     * 获取成色等级中文名（页面展示用，不参与持久化）
     *
     * @return 成色中文名（全新/九成新/八成新/七成新及以下）
     */
    public String getConditionGradeName() {
        return com.bookmarket.util.GradeUtil.name(this.conditionGrade);
    }
}
