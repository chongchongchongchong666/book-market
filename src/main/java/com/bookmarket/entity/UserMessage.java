package com.bookmarket.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 站内消息实体类（对应数据表 user_message）
 *
 * <p>个人用户端消息中心：记录下单、支付、取消、售后等业务事件通知；
 * 导航栏未读角标与消息列表分页的数据来源。</p>
 *
 * @author book-market
 */
@Data
public class UserMessage {

    /** 消息ID（主键自增） */
    private Long id;

    /** 接收用户ID */
    private Long userId;

    /** 消息标题 */
    private String title;

    /** 消息内容 */
    private String content;

    /** 类型：ORDER订单 / PAY支付 / RETURN售后 / SYSTEM系统 */
    private String type;

    /** 已读：1 是 / 0 否 */
    private Integer isRead;

    /** 关联业务ID（订单ID等，可空） */
    private Long relateId;

    /** 发送时间 */
    private LocalDateTime createTime;

    /**
     * 消息类型的中文描述（页面展示用）
     *
     * @return 中文类型名
     */
    public String getTypeText() {
        if (type == null) {
            return "系统消息";
        }
        return switch (type) {
            case "ORDER" -> "订单通知";
            case "PAY" -> "支付通知";
            case "RETURN" -> "售后通知";
            default -> "系统消息";
        };
    }
}
