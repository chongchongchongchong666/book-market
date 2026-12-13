package com.bookmarket.vo;

import com.bookmarket.entity.OrderInfo;
import com.bookmarket.entity.OrderItem;
import lombok.Data;

import java.util.List;

/**
 * 订单详情展示对象（VO）
 *
 * <p>聚合「订单主表 + 订单明细列表」，供我的订单页与订单详情页渲染。</p>
 *
 * @author book-market
 */
@Data
public class OrderDetailVO {

    /** 订单主表信息（含后端计算的总金额） */
    private OrderInfo order;

    /** 订单商品明细（含下单时刻快照） */
    private List<OrderItem> items;
}
