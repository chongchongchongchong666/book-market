package com.bookmarket.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 购物车展示对象（VO）
 *
 * <p>聚合「购物车记录 + 商品信息」，供购物车列表页渲染：
 * 包含商品名称、封面、单价、成色、库存以及购物车数量与勾选状态。</p>
 *
 * @author book-market
 */
@Data
public class CartItemVO {

    /** 购物车记录ID */
    private Long cartItemId;

    /** 商品ID */
    private Long goodsId;

    /** 商品名称 */
    private String name;

    /** 封面图片 */
    private String coverImage;

    /** 商品单价（后端金额计算基准） */
    private BigDecimal price;

    /** 成色等级 */
    private String conditionGrade;

    /** 购买数量 */
    private Integer count;

    /** 是否勾选（批量结算） */
    private Integer checked;

    /** 商品当前库存（用于前端数量上限提示） */
    private Integer stock;

    /** 商品上下架状态：1上架 0下架（下架商品禁止结算） */
    private Integer goodsStatus;

    /**
     * 计算该行小计金额（单价 × 数量）
     *
     * @return 小计金额
     */
    public BigDecimal getSubtotal() {
        if (price == null || count == null) {
            return BigDecimal.ZERO;
        }
        return price.multiply(BigDecimal.valueOf(count));
    }

    /**
     * 获取成色等级中文名（页面展示用）
     *
     * @return 成色中文名
     */
    public String getConditionGradeName() {
        return com.bookmarket.util.GradeUtil.name(this.conditionGrade);
    }
}
