package com.bookmarket.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 订单主表实体类（对应数据表 order_info）
 *
 * <p>金额 total_amount 一律由后端按商品库内价格计算，前端仅传递购物车勾选项，
 * 防止金额篡改。一个订单对应多条订单明细（order_item）。</p>
 *
 * @author book-market
 */
@Data
public class OrderInfo {

    /** 订单ID（主键自增） */
    private Long id;

    /** 订单号（唯一，如：BK20261208123045123） */
    private String orderNo;

    /** 下单用户ID（仅本人可查询，数据隔离） */
    private Long userId;

    /** 订单总金额（后端计算） */
    private BigDecimal totalAmount;

    /** 订单状态：SUBMITTED已提交 / COMPLETED已完成 */
    private String status;

    /** 收货人 */
    private String receiverName;

    /** 联系电话 */
    private String receiverPhone;

    /** 收货地址 */
    private String receiverAddress;

    /** 支付成功时间（订单生命周期追溯，未支付为 null） */
    private LocalDateTime payTime;

    /** 下单时间 */
    private LocalDateTime createTime;

    /** 最后更新时间（状态流转时刷新） */
    private LocalDateTime updateTime;
}
