package com.bookmarket.service.impl;

import com.bookmarket.entity.FeedbackOperateLog;
import com.bookmarket.entity.User;
import com.bookmarket.entity.UserFeedback;
import com.bookmarket.exception.BizException;
import com.bookmarket.mapper.FeedbackOperateLogMapper;
import com.bookmarket.mapper.UserFeedbackMapper;
import com.bookmarket.mapper.UserMapper;
import com.bookmarket.service.FeedbackService;
import com.bookmarket.service.MessageService;
import com.bookmarket.util.PageResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 意见反馈审批业务层实现类
 *
 * <p>反馈存储于独立反馈表 user_feedback，全链路闭环：</p>
 * <ul>
 *   <li>提交反馈 → 写操作日志（SUBMIT）→ 站内消息通知三类管理员；</li>
 *   <li>审批通过/驳回 → 条件更新防重复审批（PENDING → APPROVED/REJECTED）→
 *       写操作日志（APPROVE/REJECT）→ 站内消息通知反馈用户；</li>
 *   <li>事务边界：状态更新与操作日志同事务，保证状态与日志一致（无断点）；</li>
 *   <li>异常边界：反馈不存在 404、重复审批 409、内容非法 400。</li>
 * </ul>
 *
 * @author book-market
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FeedbackServiceImpl implements FeedbackService {

    /** 审批意见/驳回理由长度上限 */
    private static final int COMMENT_MAX = 500;

    /** 反馈 Mapper */
    private final UserFeedbackMapper feedbackMapper;

    /** 反馈操作日志 Mapper */
    private final FeedbackOperateLogMapper logMapper;

    /** 用户 Mapper（查询三类管理员账号） */
    private final UserMapper userMapper;

    /** 站内消息业务层（反馈收发通知） */
    private final MessageService messageService;

    /**
     * 提交意见反馈（写操作日志 + 通知三类管理员）
     *
     * @param userId   用户ID
     * @param category 反馈分类
     * @param content  反馈内容
     * @param contact  联系方式
     * @return 反馈记录
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserFeedback submit(Long userId, String category, String content, String contact) {
        // ---------- 1. 参数校验（异常边界） ----------
        String text = content == null ? "" : content.trim();
        if (text.length() < 10 || text.length() > 500) {
            throw new BizException(400, "反馈内容须为 10~500 个字符");
        }
        if (contact != null && contact.trim().length() > 50) {
            throw new BizException(400, "联系方式不能超过 50 个字符");
        }
        String cat = normalizeCategory(category);

        // ---------- 2. 落库（独立反馈表 user_feedback，初始状态 PENDING） ----------
        UserFeedback feedback = new UserFeedback();
        feedback.setUserId(userId);
        feedback.setCategory(cat);
        feedback.setContent(text);
        feedback.setContact(contact == null || contact.isBlank() ? null : contact.trim());
        feedback.setStatus(UserFeedback.STATUS_PENDING);
        feedbackMapper.insert(feedback);

        // ---------- 3. 写操作日志（SUBMIT，与落库同事务） ----------
        writeLog(feedback.getId(), userId, null, FeedbackOperateLog.ACTION_SUBMIT, null);
        log.info("收到意见反馈：userId={}, category={}, feedbackId={}", userId, cat, feedback.getId());

        // ---------- 4. 通知三类管理员（消息失败不阻断提交主流程） ----------
        notifyAdmins(feedback);
        return feedback;
    }

    /**
     * 查询用户的反馈记录（仅本人）
     *
     * @param userId 用户ID
     * @return 反馈列表
     */
    @Override
    public List<UserFeedback> listByUser(Long userId) {
        return feedbackMapper.selectByUserId(userId);
    }

    /**
     * 管理侧分页查询全部反馈
     *
     * @param status   状态筛选
     * @param category 分类筛选
     * @param keyword  关键字
     * @param page     页码
     * @param pageSize 每页条数
     * @return 反馈分页结果
     */
    @Override
    public PageResult<UserFeedback> pageAll(String status, String category, String keyword, int page, int pageSize) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(50, Math.max(1, pageSize));
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        String st = status == null || status.isBlank() ? null : status;
        String cat = category == null || category.isBlank() ? null : category;
        long total = feedbackMapper.countAll(st, cat, kw);
        List<UserFeedback> list = feedbackMapper.selectPage(st, cat, kw,
                (safePage - 1) * safeSize, safeSize);
        return new PageResult<>(safePage, safeSize, total, list);
    }

    /**
     * 审批通过反馈（状态机流转 + 操作日志 + 通知用户）
     *
     * @param feedbackId 反馈ID
     * @param admin      当前登录的管理员
     * @param comment    通过意见
     * @return 更新后的反馈记录
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserFeedback approve(Long feedbackId, User admin, String comment) {
        return doApprove(feedbackId, admin, comment, UserFeedback.STATUS_APPROVED,
                FeedbackOperateLog.ACTION_APPROVE, "审批通过");
    }

    /**
     * 审批驳回反馈（状态机流转 + 操作日志 + 通知用户）
     *
     * @param feedbackId 反馈ID
     * @param admin      当前登录的管理员
     * @param reason     驳回理由
     * @return 更新后的反馈记录
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserFeedback reject(Long feedbackId, User admin, String reason) {
        return doApprove(feedbackId, admin, reason, UserFeedback.STATUS_REJECTED,
                FeedbackOperateLog.ACTION_REJECT, "审批驳回");
    }

    /**
     * 查询反馈的完整操作日志
     *
     * @param feedbackId 反馈ID
     * @return 操作日志列表（时间正序）
     */
    @Override
    public List<FeedbackOperateLog> listLogs(Long feedbackId) {
        return logMapper.selectByFeedbackId(feedbackId);
    }

    /**
     * 统计待审批反馈数
     *
     * @return 待审批反馈数
     */
    @Override
    public long countPending() {
        return feedbackMapper.countPending();
    }

    /* ==================== 私有辅助方法 ==================== */

    /**
     * 审批核心流程（通过/驳回共用）：校验 → 条件更新 → 写日志 → 通知用户
     *
     * @param feedbackId   反馈ID
     * @param admin        当前登录的管理员
     * @param comment      审批意见（通过意见 / 驳回理由）
     * @param targetStatus 目标状态（APPROVED / REJECTED）
     * @param logAction    操作日志动作（APPROVE / REJECT）
     * @param resultLabel  结果标签（用于消息文案）
     * @return 更新后的反馈记录
     */
    private UserFeedback doApprove(Long feedbackId, User admin, String comment,
                                   String targetStatus, String logAction, String resultLabel) {
        // ---------- 1. 校验审批意见（异常边界：400） ----------
        String text = comment == null ? "" : comment.trim();
        if (text.isEmpty() || text.length() > COMMENT_MAX) {
            throw new BizException(400, "审批意见须为 1~500 个字符");
        }
        // ---------- 2. 校验反馈存在性（异常边界：404） ----------
        UserFeedback feedback = feedbackMapper.selectById(feedbackId);
        if (feedback == null) {
            throw new BizException(404, "反馈不存在");
        }
        // ---------- 3. 条件更新防重复审批（异常边界：409） ----------
        // 仅 PENDING 状态可流转；并发/重复审批时影响行数为 0
        int updated = feedbackMapper.updateStatus(feedbackId, targetStatus, text,
                admin.getId(), admin.getNickname());
        if (updated == 0) {
            throw new BizException(409, "该反馈已被审批，请勿重复操作（审批仅可执行一次）");
        }

        // ---------- 4. 写操作日志（与状态更新同事务，保证一致） ----------
        writeLog(feedbackId, admin.getId(), admin.getNickname(), logAction, text);
        log.info("反馈已{}：feedbackId={}, adminId={}", resultLabel, feedbackId, admin.getId());

        // ---------- 5. 通知反馈用户（消息失败不阻断审批主流程） ----------
        try {
            messageService.send(feedback.getUserId(), "你的反馈已" + resultLabel,
                    "你在卷卷书市提交的反馈（编号 " + feedbackId + "）" + resultLabel + "：" + text,
                    "SYSTEM", feedbackId);
        } catch (Exception e) {
            log.warn("审批结果通知发送失败：feedbackId={}, err={}", feedbackId, e.getMessage());
        }
        return feedbackMapper.selectById(feedbackId);
    }

    /**
     * 写入反馈操作日志（提交/审批统一入口，失败回滚事务保证链路完整）
     *
     * @param feedbackId   反馈ID
     * @param operatorId   操作人ID
     * @param operatorName 操作人昵称（提交时为 null，展示用提交用户ID）
     * @param action       操作类型（SUBMIT/APPROVE/REJECT）
     * @param detail       操作详情
     */
    private void writeLog(Long feedbackId, Long operatorId, String operatorName, String action, String detail) {
        FeedbackOperateLog opLog = new FeedbackOperateLog();
        opLog.setFeedbackId(feedbackId);
        opLog.setOperatorId(operatorId);
        opLog.setOperatorName(operatorName);
        opLog.setAction(action);
        opLog.setDetail(detail);
        logMapper.insert(opLog);
    }

    /**
     * 归一化反馈分类（非法值回落为 OTHER）
     *
     * @param category 原始分类
     * @return 合法分类值
     */
    private String normalizeCategory(String category) {
        if (category == null) {
            return "OTHER";
        }
        switch (category.trim().toUpperCase()) {
            case "SUGGEST":
            case "BUG":
            case "GOODS":
            case "SERVICE":
                return category.trim().toUpperCase();
            default:
                return "OTHER";
        }
    }

    /**
     * 给三类管理员（ADMIN/MERCHANT/FINANCE）发送反馈到达站内消息
     *
     * <p>单个管理员消息失败不影响其他管理员接收（逐个 try/catch）。</p>
     *
     * @param feedback 新提交的反馈
     */
    private void notifyAdmins(UserFeedback feedback) {
        List<User> admins = userMapper.selectAdmins();
        String preview = feedback.getContent().length() > 40
                ? feedback.getContent().substring(0, 40) + "…"
                : feedback.getContent();
        for (User admin : admins) {
            try {
                messageService.send(admin.getId(), "收到新的意见反馈",
                        "用户提交了一条" + feedback.getCategoryText() + "（编号 " + feedback.getId() + "）：" + preview,
                        "SYSTEM", feedback.getId());
            } catch (Exception e) {
                log.warn("反馈通知管理员失败：adminId={}, err={}", admin.getId(), e.getMessage());
            }
        }
    }
}
