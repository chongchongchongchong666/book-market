package com.bookmarket.service;

import com.bookmarket.entity.FeedbackOperateLog;
import com.bookmarket.entity.User;
import com.bookmarket.entity.UserFeedback;
import com.bookmarket.util.PageResult;

import java.util.List;

/**
 * 意见反馈审批业务层接口
 *
 * <p>反馈信息存储于独立反馈表 user_feedback，审批状态机：
 * PENDING待审批 → APPROVED审批通过 / REJECTED审批驳回（终态）。</p>
 * <ul>
 *   <li>普通用户：提交反馈（10~500 字），仅可查看本人反馈与审批结果；</li>
 *   <li>管理员（ADMIN/MERCHANT/FINANCE）：查看全部反馈、筛选、审批通过/驳回；</li>
 *   <li>全链路留痕：提交/审批均写入操作日志（feedback_operate_log），可追溯；</li>
 *   <li>提交后通知三类管理员，审批后通知反馈用户。</li>
 * </ul>
 *
 * @author book-market
 */
public interface FeedbackService {

    /**
     * 提交意见反馈（写操作日志 + 通知 ADMIN/MERCHANT/FINANCE 三类管理员）
     *
     * @param userId   用户ID
     * @param category 反馈分类（SUGGEST/BUG/GOODS/SERVICE/OTHER）
     * @param content  反馈内容（10~500 字）
     * @param contact  联系方式（选填，≤50 字）
     * @return 反馈记录
     */
    UserFeedback submit(Long userId, String category, String content, String contact);

    /**
     * 查询用户的反馈记录（普通用户仅能查本人，按提交时间倒序）
     *
     * @param userId 用户ID
     * @return 反馈列表
     */
    List<UserFeedback> listByUser(Long userId);

    /**
     * 管理侧分页查询全部反馈（ADMIN/MERCHANT/FINANCE 专用，支持状态/分类/关键字筛选）
     *
     * @param status   状态筛选（可空：PENDING/APPROVED/REJECTED）
     * @param category 分类筛选（可空）
     * @param keyword  内容/联系方式关键字（可空）
     * @param page     页码（从 1 开始）
     * @param pageSize 每页条数
     * @return 反馈分页结果
     */
    PageResult<UserFeedback> pageAll(String status, String category, String keyword, int page, int pageSize);

    /**
     * 审批通过反馈（写操作日志 + 通知反馈用户 + 防重复审批）
     *
     * @param feedbackId 反馈ID
     * @param admin      当前登录的管理员
     * @param comment    通过意见（1~500 字）
     * @return 更新后的反馈记录
     */
    UserFeedback approve(Long feedbackId, User admin, String comment);

    /**
     * 审批驳回反馈（写操作日志 + 通知反馈用户 + 防重复审批）
     *
     * @param feedbackId 反馈ID
     * @param admin      当前登录的管理员
     * @param reason     驳回理由（1~500 字）
     * @return 更新后的反馈记录
     */
    UserFeedback reject(Long feedbackId, User admin, String reason);

    /**
     * 查询反馈的完整操作日志（提交/审批链路追溯）
     *
     * @param feedbackId 反馈ID
     * @return 操作日志列表（时间正序）
     */
    List<FeedbackOperateLog> listLogs(Long feedbackId);

    /**
     * 统计待审批反馈数（管理端待办角标）
     *
     * @return 待审批反馈数
     */
    long countPending();
}
