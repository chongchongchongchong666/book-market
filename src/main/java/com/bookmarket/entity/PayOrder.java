package com.bookmarket.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 支付单实体类（对应数据表 pay_order）
 *
 * <p>模拟支付流程：一个订单对应一个支付单。
 * pay_status 状态机：UNPAID 待支付 → PAID 已支付；
 * notify_count 记录回调通知次数（重复通知幂等处理依据）。</p>
 *
 * @author book-market
 */
@Data
public class PayOrder {

    /** 支付单ID（主键自增） */
    private Long id;

    /** 支付单号（唯一，模拟第三方支付交易号） */
    private String payNo;

    /** 业务订单ID（关联 order_info.id） */
    private Long orderId;

    /** 业务订单号（冗余，方便回调核验） */
    private String orderNo;

    /** 支付金额（后端按订单金额写入） */
    private BigDecimal amount;

    /** 支付方式：WECHAT微信 / BALANCE余额 */
    private String payType;

    /** 支付状态：UNPAID待支付 / PAID已支付 */
    private String payStatus;

    /** 支付成功时间 */
    private LocalDateTime payTime;

    /** 回调通知次数（含重复通知，用于幂等验证） */
    private Integer notifyCount;

    /** 创建时间 */
    private LocalDateTime createTime;
}
