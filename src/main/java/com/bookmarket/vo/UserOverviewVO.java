package com.bookmarket.vo;

import lombok.Data;

/**
 * 个人中心数据概览视图对象
 *
 * <p>个人中心首页展示的用户资产卡片数据：订单总数、收藏数、未读消息数、地址数。</p>
 *
 * @author book-market
 */
@Data
public class UserOverviewVO {

    /** 订单总数 */
    private long orderCount;

    /** 收藏商品数 */
    private long favoriteCount;

    /** 未读消息数 */
    private long unreadMessageCount;

    /** 收货地址数 */
    private long addressCount;
}
