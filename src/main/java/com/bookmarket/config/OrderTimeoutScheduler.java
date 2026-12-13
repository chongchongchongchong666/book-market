package com.bookmarket.config;

import com.bookmarket.service.OrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 超时未支付订单自动关单定时任务
 *
 * <p>业务背景：用户下单后若一直不付款，库存会被永久占用——商品页仍显示
 * 「有货」但实际卖不出去。二手书场景库存本就稀缺，这是最影响成交的库存泄漏。
 * pay_order 表的 idx_pay_status 索引注释早已写明「超时关单扫描」，本类补齐该能力。</p>
 *
 * <p>并发安全：每张订单独立走 {@code updateStatusFrom(SUBMITTED -> CANCELLED)}
 * 条件更新。与用户手动取消、支付回调（updatePaidFrom）三方互斥——任何一方先完成，
 * 其余两方受影响行数为 0 即跳过，不会重复回增库存。</p>
 *
 * <p>可配置：超时阈值、扫描周期、单批上限均可由配置覆盖；enabled=false 可整体关闭。</p>
 *
 * @author book-market
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderTimeoutScheduler {

    /** 订单业务层 */
    private final OrderService orderService;

    /** 是否启用自动关单（默认启用） */
    @Value("${book.order.auto-cancel.enabled:true}")
    private boolean enabled;

    /** 超时阈值（分钟）：下单后超过该时长未支付即自动关闭 */
    @Value("${book.order.auto-cancel.timeout-minutes:30}")
    private int timeoutMinutes;

    /** 单批处理上限（防止一次性处理过多造成长事务） */
    @Value("${book.order.auto-cancel.batch-size:100}")
    private int batchSize;

    /**
     * 定时扫描并关闭超时未支付订单
     *
     * <p>默认每 5 分钟执行一次（fixedDelay：上次执行结束后再计时，
     * 避免任务堆积）。异常仅记录日志不抛出，避免调度线程被中断。</p>
     */
    @Scheduled(fixedDelayString = "${book.order.auto-cancel.interval-ms:300000}", initialDelay = 60000)
    public void cancelExpiredOrders() {
        if (!enabled) {
            return;
        }
        try {
            orderService.cancelExpired(timeoutMinutes, batchSize);
        } catch (Exception e) {
            // 定时任务异常不得中断调度线程，记录日志待人工排查
            log.error("超时订单自动关单任务执行失败：", e);
        }
    }
}
