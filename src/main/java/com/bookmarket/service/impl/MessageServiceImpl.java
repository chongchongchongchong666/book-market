package com.bookmarket.service.impl;

import com.bookmarket.entity.UserMessage;
import com.bookmarket.exception.BizException;
import com.bookmarket.mapper.UserMessageMapper;
import com.bookmarket.service.MessageService;
import com.bookmarket.util.PageResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 站内消息业务层实现类
 *
 * <p>业务事件（下单/支付/取消/售后）产生站内通知；
 * 消息发送失败不阻断主业务（仅记日志），保证交易链路稳定性。</p>
 *
 * @author book-market
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MessageServiceImpl implements MessageService {

    /** 站内消息 Mapper */
    private final UserMessageMapper messageMapper;

    /**
     * 发送站内消息
     *
     * @param userId   接收用户ID
     * @param title    消息标题
     * @param content  消息内容
     * @param type     类型
     * @param relateId 关联业务ID
     * @return 消息实体
     */
    @Override
    public UserMessage send(Long userId, String title, String content, String type, Long relateId) {
        UserMessage message = new UserMessage();
        message.setUserId(userId);
        message.setTitle(title);
        message.setContent(content);
        message.setType(type);
        message.setRelateId(relateId);
        message.setIsRead(0);
        messageMapper.insert(message);
        log.info("站内消息已发送：userId={}, title={}", userId, title);
        return message;
    }

    /**
     * 分页查询用户消息
     *
     * @param userId     用户ID
     * @param unreadOnly true 仅查未读
     * @param page       页码
     * @param pageSize   每页条数
     * @return 消息分页结果
     */
    @Override
    public PageResult<UserMessage> pageByUser(Long userId, boolean unreadOnly, int page, int pageSize) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(50, Math.max(1, pageSize));
        long total = messageMapper.countByUser(userId, unreadOnly);
        List<UserMessage> list = messageMapper.selectPageByUser(userId, unreadOnly,
                (safePage - 1) * safeSize, safeSize);
        return new PageResult<>(safePage, safeSize, total, list);
    }

    /**
     * 统计用户未读消息数
     *
     * @param userId 用户ID
     * @return 未读消息数
     */
    @Override
    public long unreadCount(Long userId) {
        return messageMapper.countUnread(userId);
    }

    /**
     * 标记单条消息已读（仅本人）
     *
     * @param userId 用户ID
     * @param id     消息ID
     */
    @Override
    public void markRead(Long userId, Long id) {
        UserMessage message = messageMapper.selectById(id);
        if (message == null || !userId.equals(message.getUserId())) {
            // 越权与不存在统一按「不存在」处理，不泄露他人消息
            throw new BizException(404, "消息不存在");
        }
        messageMapper.markRead(id, userId);
    }

    /**
     * 全部标记已读
     *
     * @param userId 用户ID
     */
    @Override
    public void markAllRead(Long userId) {
        messageMapper.markAllRead(userId);
    }
}
