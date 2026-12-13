package com.bookmarket.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 购物车项实体类（对应数据表 cart_item）
 *
 * <p>数据隔离：每个用户拥有独立购物车，(user_id, goods_id) 唯一约束防止重复加购。
 * checked 字段支持「批量选中结算」场景。</p>
 *
 * @author book-market
 */
@Data
public class CartItem {

    /** 购物车记录ID（主键自增） */
    private Long id;

    /** 用户ID（数据隔离依据） */
    private Long userId;

    /** 商品ID */
    private Long goodsId;

    /** 购买数量 */
    private Integer count;

    /** 是否选中：1选中 0未选中（批量结算勾选依据） */
    private Integer checked;

    /** 加入购物车时间 */
    private LocalDateTime createTime;
}
