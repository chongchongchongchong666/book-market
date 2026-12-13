package com.bookmarket.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 收货地址簿实体类（对应数据表 user_address）
 *
 * <p>个人用户端常用收货地址维护，下单时快速选择填入收货信息；
 * 每个用户最多维护若干条地址，其中一条为默认地址。</p>
 *
 * @author book-market
 */
@Data
public class UserAddress {

    /** 地址ID（主键自增） */
    private Long id;

    /** 归属用户ID（数据隔离依据） */
    private Long userId;

    /** 收货人 */
    private String receiverName;

    /** 联系电话 */
    private String receiverPhone;

    /** 收货地址 */
    private String receiverAddress;

    /** 默认地址：1 是 / 0 否 */
    private Integer isDefault;

    /** 创建时间 */
    private LocalDateTime createTime;

    /** 更新时间 */
    private LocalDateTime updateTime;
}
