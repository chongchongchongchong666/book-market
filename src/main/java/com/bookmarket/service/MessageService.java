package com.bookmarket.service;

import com.bookmarket.entity.UserMessage;
import com.bookmarket.util.PageResult;

/**
 * 站内消息业务层接口
 *
 * <p>个人用户端消息中心：业务事件（下单/支付/取消/售后）产生通知，
 * 用户可分页查看、标记已读；导航栏未读角标实时统计。</p>
 *
 * @author book-market
 */
public interface MessageService {

    /**
     * 发送站内消息（业务事件触发点调用）
     *
     * @param userId   接收用户ID
     * @param title    消息标题
     * @param content  消息内容
     * @param type     类型：ORDER/PAY/RETURN/SYSTEM
     * @param relateId 关联业务ID（订单ID等，可空）
     * @return 消息实体
     */
    UserMessage send(Long userId, String title, String content, String type, Long relateId);

    /**
     * 分页查询用户消息（可选仅看未读）
     *
     * @param userId     用户ID
     * @param unreadOnly true 仅查未读
     * @param page       页码（从 1 开始）
     * @param pageSize   每页条数
     * @return 消息分页结果
     */
    PageResult<UserMessage> pageByUser(Long userId, boolean unreadOnly, int page, int pageSize);

    /**
     * 统计用户未读消息数（导航栏角标）
     *
     * @param userId 用户ID
     * @return 未读消息数
     */
    long unreadCount(Long userId);

    /**
     * 标记单条消息已读（仅本人，越权抛业务异常）
     *
     * @param userId 用户ID
     * @param id     消息ID
     */
    void markRead(Long userId, Long id);

    /**
     * 全部标记已读
     *
     * @param userId 用户ID
     */
    void markAllRead(Long userId);
}
