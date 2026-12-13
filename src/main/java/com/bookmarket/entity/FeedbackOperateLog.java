package com.bookmarket.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 反馈审批操作日志实体类（对应数据表 feedback_operate_log）
 *
 * <p>全链路留痕：用户提交（SUBMIT）、管理员审批通过（APPROVE）、
 * 审批驳回（REJECT）均记录在案，保证反馈审批流程可追溯。</p>
 *
 * @author book-market
 */
@Data
public class FeedbackOperateLog {

    /** 操作常量：用户提交反馈 */
    public static final String ACTION_SUBMIT = "SUBMIT";

    /** 操作常量：管理员审批通过 */
    public static final String ACTION_APPROVE = "APPROVE";

    /** 操作常量：管理员审批驳回 */
    public static final String ACTION_REJECT = "REJECT";

    /** 日志ID（主键自增） */
    private Long id;

    /** 关联反馈ID */
    private Long feedbackId;

    /** 操作人ID（提交时为用户，审批时为管理员） */
    private Long operatorId;

    /** 操作人昵称（冗余快照，防止账号改名后无法追溯） */
    private String operatorName;

    /** 操作类型：SUBMIT / APPROVE / REJECT */
    private String action;

    /** 操作详情（审批意见 / 驳回理由，提交时为空） */
    private String detail;

    /** 操作时间 */
    private LocalDateTime createTime;

    /**
     * 操作类型的中文描述（页面展示用）
     *
     * @return 中文操作名
     */
    public String getActionText() {
        switch (action == null ? "" : action) {
            case ACTION_SUBMIT: return "提交反馈";
            case ACTION_APPROVE: return "审批通过";
            case ACTION_REJECT: return "审批驳回";
            default: return action;
        }
    }
}
