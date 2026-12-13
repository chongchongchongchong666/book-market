package com.bookmarket.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 支付状态响应对象（VO）
 *
 * <p>模拟支付接口的标准响应结构：前端统一依据 payStatus 渲染收银台状态。</p>
 *
 * @author book-market
 */
@Data
public class PayStatusVO {

    /** 支付单号（模拟第三方交易号） */
    private String payNo;

    /** 业务订单号 */
    private String orderNo;

    /** 支付金额 */
    private BigDecimal amount;

    /** 支付状态：UNPAID待支付 / PAID已支付 */
    private String payStatus;

    /** 支付方式：WECHAT微信 / BALANCE余额 */
    private String payType;

    /** 支付成功时间 */
    private LocalDateTime payTime;

    /** 回调通知次数（含重复通知） */
    private Integer notifyCount;

    /** 业务订单状态（联动更新后的状态） */
    private String orderStatus;
}
