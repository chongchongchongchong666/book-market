package com.bookmarket.entity;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 订单明细实体类（对应数据表 order_item）
 *
 * <p>保存下单时刻的商品快照（名称、封面、成交单价），
 * 即使商品后续被修改/下架，历史订单仍可正确展示。</p>
 *
 * @author book-market
 */
@Data
public class OrderItem {

    /** 明细ID（主键自增） */
    private Long id;

    /** 所属订单ID（外键逻辑关联 order_info.id） */
    private Long orderId;

    /** 商品ID */
    private Long goodsId;

    /** 商品名称（下单时刻快照） */
    private String goodsName;

    /** 封面图片（快照） */
    private String coverImage;

    /** 成交单价（快照，后端按商品库内价格写入） */
    private BigDecimal price;

    /** 购买数量 */
    private Integer count;
}
