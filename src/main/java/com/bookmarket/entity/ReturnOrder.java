package com.bookmarket.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 退货退款流水实体类（对应数据表 return_order）
 *
 * <p>承载退货退款全流程流水记录：用户提交申请（原因 + 凭证）→
 * 流水管理员审核（通过自动退款 / 驳回）→ 订单状态与库存联动。
 * 状态机：PENDING（待审核）→ REFUNDED（已退款）/ REJECTED（已驳回）。</p>
 *
 * @author book-market
 */
@Data
public class ReturnOrder {

    /* ==================== 状态常量 ==================== */

    /** 状态：待审核 */
    public static final String STATUS_PENDING = "PENDING";

    /** 状态：已退款（审核通过并自动退款完成） */
    public static final String STATUS_REFUNDED = "REFUNDED";

    /** 状态：已驳回 */
    public static final String STATUS_REJECTED = "REJECTED";

    /* ==================== 持久化字段 ==================== */

    /** 退货单ID（主键自增） */
    private Long id;

    /** 退货单号（唯一） */
    private String returnNo;

    /** 原订单ID */
    private Long orderId;

    /** 原订单号 */
    private String orderNo;

    /** 申请用户ID */
    private Long userId;

    /** 退款金额（订单实付金额） */
    private BigDecimal orderAmount;

    /** 退货原因 */
    private String reason;

    /** 退货凭证图片地址 */
    private String evidenceImage;

    /** 状态：PENDING / REFUNDED / REJECTED */
    private String status;

    /** 审核人（流水管理员）ID */
    private Long auditBy;

    /** 审核人名称（快照） */
    private String auditByName;

    /** 审核备注 */
    private String auditRemark;

    /** 审核时间 */
    private LocalDateTime auditTime;

    /** 申请时间 */
    private LocalDateTime createTime;

    /**
     * 获取状态中文名（页面展示用，不参与持久化）
     *
     * @return 状态中文名
     */
    public String getStatusName() {
        if (status == null) {
            return "未知";
        }
        return switch (status) {
            case STATUS_PENDING -> "待审核";
            case STATUS_REFUNDED -> "已退款";
            case STATUS_REJECTED -> "已驳回";
            default -> "未知";
        };
    }
}
