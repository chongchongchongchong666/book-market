package com.bookmarket.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 意见反馈实体类（对应独立反馈表 user_feedback）
 *
 * <p>审批状态机：PENDING待审批 → APPROVED审批通过 / REJECTED审批驳回（终态）。
 * ADMIN / MERCHANT / FINANCE 三类管理员均可接收并审批；
 * 普通用户仅能查看本人反馈，管理员可查看全部反馈。</p>
 *
 * @author book-market
 */
@Data
public class UserFeedback {

    /** 状态常量：待审批（初始状态） */
    public static final String STATUS_PENDING = "PENDING";

    /** 状态常量：审批通过（终态） */
    public static final String STATUS_APPROVED = "APPROVED";

    /** 状态常量：审批驳回（终态） */
    public static final String STATUS_REJECTED = "REJECTED";

    /** 反馈ID（主键自增） */
    private Long id;

    /** 提交用户ID */
    private Long userId;

    /** 反馈分类：SUGGEST功能建议 / BUG问题反馈 / GOODS商品问题 / SERVICE服务体验 / OTHER其他 */
    private String category;

    /** 反馈内容 */
    private String content;

    /** 联系方式（选填） */
    private String contact;

    /** 状态：PENDING待审批 / APPROVED审批通过 / REJECTED审批驳回 */
    private String status;

    /** 审批意见（通过意见 / 驳回理由） */
    private String reply;

    /** 审批的管理员ID */
    private Long replyUserId;

    /** 审批的管理员昵称（冗余快照，便于追溯） */
    private String replyUserName;

    /** 审批时间 */
    private LocalDateTime replyTime;

    /** 提交时间 */
    private LocalDateTime createTime;

    /**
     * 状态的中文描述（页面展示用）
     *
     * @return 中文状态名
     */
    public String getStatusText() {
        if (STATUS_APPROVED.equals(status)) {
            return "审批通过";
        }
        if (STATUS_REJECTED.equals(status)) {
            return "审批驳回";
        }
        return "待审批";
    }

    /**
     * 是否处于待审批状态（驱动管理端审批按钮展示）
     *
     * @return true 待审批
     */
    public boolean isPending() {
        return STATUS_PENDING.equals(status);
    }

    /**
     * 反馈分类的中文描述（页面展示用）
     *
     * @return 中文分类名
     */
    public String getCategoryText() {
        switch (category == null ? "OTHER" : category) {
            case "SUGGEST": return "功能建议";
            case "BUG": return "问题反馈";
            case "GOODS": return "商品问题";
            case "SERVICE": return "服务体验";
            default: return "其他";
        }
    }
}
