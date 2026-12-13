package com.bookmarket.service.impl;

import com.bookmarket.entity.OrderInfo;
import com.bookmarket.entity.PayOrder;
import com.bookmarket.entity.User;
import com.bookmarket.exception.BizException;
import com.bookmarket.mapper.OrderInfoMapper;
import com.bookmarket.mapper.PayOrderMapper;
import com.bookmarket.service.MessageService;
import com.bookmarket.service.PayService;
import com.bookmarket.vo.PayStatusVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 模拟支付业务层实现类
 *
 * <p>支付状态机：UNPAID -> PAID（条件更新防重复）。
 * 链路：createPayOrder（建单）→ confirmPay（密码确认）→ handleNotify（回调核验+幂等）→ 订单状态更新。</p>
 *
 * @author book-market
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PayServiceImpl implements PayService {

    /** 支付单 Mapper */
    private final PayOrderMapper payOrderMapper;

    /** 订单 Mapper（订单状态联动更新） */
    private final OrderInfoMapper orderInfoMapper;

    /** 站内消息业务层（支付成功通知） */
    private final MessageService messageService;

    /** 演示支付密码（模拟环境固定值，可由配置覆盖） */
    @org.springframework.beans.factory.annotation.Value("${book.pay.demo-password:123456}")
    private String demoPayPassword;

    /** 订单状态常量 */
    private static final String ORDER_SUBMITTED = "SUBMITTED";
    private static final String ORDER_PAID = "PAID";

    /**
     * 创建支付单（幂等：同一订单重复进入收银台返回原支付单）
     *
     * @param orderId 业务订单ID
     * @param user    当前用户
     * @return 支付状态
     */
    @Override
    public PayStatusVO createPayOrder(Long orderId, User user) {
        // 1. 订单归属校验（仅本人订单可发起支付，防越权）
        OrderInfo order = orderInfoMapper.selectByIdAndUserId(orderId, user.getId());
        if (order == null) {
            throw new BizException(404, "订单不存在或无权支付");
        }
        // 2. 状态白名单：仅待支付订单可发起支付
        //    已支付不可重复发起；已取消/已完成/已退货一律拒绝——
        //    防止「取消订单后仍能支付成功」造成库存双倍回增、账实不符
        if (ORDER_PAID.equals(order.getStatus())) {
            throw new BizException(400, "订单已支付，无需重复支付");
        }
        if (!ORDER_SUBMITTED.equals(order.getStatus())) {
            throw new BizException(400, "订单当前状态不可支付（可能已取消或已完成），请刷新后查看");
        }
        // 3. 幂等：已有支付单直接返回
        PayOrder exist = payOrderMapper.selectByOrderId(orderId);
        if (exist != null) {
            return toVO(exist, order.getStatus());
        }
        // 4. 新建支付单（金额取订单后端计算金额，前端传值不被信任）
        PayOrder payOrder = new PayOrder();
        payOrder.setPayNo(generatePayNo());
        payOrder.setOrderId(order.getId());
        payOrder.setOrderNo(order.getOrderNo());
        payOrder.setAmount(order.getTotalAmount());
        payOrder.setPayStatus("UNPAID");
        payOrder.setNotifyCount(0);
        payOrderMapper.insert(payOrder);
        log.info("支付单创建成功：payNo={}, orderNo={}, amount={}", payOrder.getPayNo(), order.getOrderNo(), payOrder.getAmount());
        return toVO(payOrder, order.getStatus());
    }

    /**
     * 查询支付状态（仅支付单所属订单的下单用户可查）
     *
     * @param payNo 支付单号
     * @param user  当前登录用户
     * @return 支付状态
     */
    @Override
    public PayStatusVO queryStatus(String payNo, User user) {
        PayOrder payOrder = getPayOrder(payNo);
        // 归属校验：SQL 层按 user_id 过滤，越权一律按「不存在」处理
        OrderInfo order = requireOwnedOrder(payOrder, user);
        return toVO(payOrder, order.getStatus());
    }

    /**
     * 支付确认：密码校验 -> 模拟支付成功 -> 触发支付结果回调处理
     *
     * @param payNo       支付单号
     * @param payPassword 6 位支付密码
     * @param payType     支付方式
     * @param user        当前用户
     * @return 支付状态
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public PayStatusVO confirmPay(String payNo, String payPassword, String payType, User user) {
        PayOrder payOrder = getPayOrder(payNo);
        // 0. 归属校验：仅本人订单的支付单可确认支付（防凭 payNo 越权支付他人订单）
        requireOwnedOrder(payOrder, user);
        // 1. 支付密码校验（6 位数字格式 + 演示密码）
        if (payPassword == null || !payPassword.matches("\\d{6}")) {
            throw new BizException(400, "支付密码须为 6 位数字");
        }
        if (!demoPayPassword.equals(payPassword)) {
            throw new BizException(400, "支付密码错误，请重试");
        }
        // 2. 幂等保护：已支付订单直接返回（模拟重复提交）
        if ("PAID".equals(payOrder.getPayStatus())) {
            log.info("重复支付确认，幂等返回：payNo={}", payNo);
            return toVO(payOrder, ORDER_PAID);
        }
        // 3. 模拟第三方支付成功 -> 触发「支付结果回调」处理（与真实异步通知同构）
        //    支付方式必须透传进回调链路，否则 markPaid 会用支付单里的旧值（NULL）覆盖
        PayStatusVO result = handleNotify(payNo, payType, user);
        return result;
    }

    /**
     * 支付结果回调处理（模拟第三方异步通知，幂等设计）
     *
     * <p>核验：支付单存在、归属当前用户、金额与订单金额一致；
     * 幂等：markPaid 条件更新（UNPAID->PAID）失败即重复通知，仅累加 notify_count；
     * 联动：订单状态 SUBMITTED -> PAID（条件更新，订单已被取消则整体回滚）。</p>
     *
     * @param payNo   支付单号
     * @param payType 支付方式（可空：回调链路未携带时保留支付单原值）
     * @param user    当前登录用户
     * @return 支付状态
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public PayStatusVO handleNotify(String payNo, String payType, User user) {
        PayOrder payOrder = getPayOrder(payNo);
        // 1. 回调核验：归属当前用户 + 支付单金额必须与订单金额一致（防篡改）
        OrderInfo order = requireOwnedOrder(payOrder, user);
        if (payOrder.getAmount().compareTo(order.getTotalAmount()) != 0) {
            throw new BizException(400, "回调核验失败：支付金额与订单金额不一致");
        }
        // 2. 条件更新支付单（幂等核心）：affectedRows=0 即重复通知
        int affected = payOrderMapper.markPaid(payNo, payType);
        if (affected == 0) {
            // 重复通知：不重复更新订单，仅累加通知次数留痕
            payOrderMapper.increaseNotifyCount(payNo);
            log.info("收到重复支付通知（幂等处理）：payNo={}, notifyCount={}", payNo, payOrder.getNotifyCount() + 1);
        } else {
            // 首次通知：订单状态 SUBMITTED -> PAID 条件更新并落支付时间
            // 条件更新是防「取消后仍可支付」的最后一道闸：
            // 订单在支付单 UNPAID 期间被取消（库存已回增）时，affected=0，
            // 抛异常触发事务回滚，支付单回到 UNPAID，库存与订单状态保持一致
            int orderUpdated = orderInfoMapper.updatePaidFrom(order.getId(), ORDER_SUBMITTED,
                    ORDER_PAID, java.time.LocalDateTime.now());
            if (orderUpdated == 0) {
                log.warn("支付回调被拒绝：订单状态已变化，orderNo={}, 当前状态={}", order.getOrderNo(), order.getStatus());
                throw new BizException(400, "订单状态已变化（可能已取消），本次支付未生效");
            }
            payOrderMapper.increaseNotifyCount(payNo);
            // 站内消息：支付成功通知
            messageService.send(order.getUserId(), "支付成功",
                    String.format("订单 %s 支付成功（¥%s），请留意收货。", order.getOrderNo(), order.getTotalAmount()),
                    "PAY", order.getId());
            log.info("支付回调处理成功：payNo={}, orderNo={}, payType={}, 状态更新为 PAID",
                    payNo, order.getOrderNo(), payType);
        }
        // 3. 返回最新支付状态
        PayOrder latest = getPayOrder(payNo);
        return toVO(latest, ORDER_PAID);
    }

    /* ==================== 私有辅助方法 ==================== */

    /**
     * 校验支付单归属：支付单所属订单必须是当前登录用户本人订单
     *
     * @param payOrder 支付单
     * @param user     当前登录用户
     * @return 归属用户的订单实体
     */
    private OrderInfo requireOwnedOrder(PayOrder payOrder, User user) {
        if (user == null) {
            throw new BizException(401, "请先登录后再支付");
        }
        OrderInfo order = orderInfoMapper.selectByIdAndUserId(payOrder.getOrderId(), user.getId());
        if (order == null) {
            // 越权与不存在统一返回 404，不泄露他人支付单信息
            throw new BizException(404, "支付单不存在或无权操作");
        }
        return order;
    }

    /**
     * 查询支付单（不存在抛 404）
     *
     * @param payNo 支付单号
     * @return 支付单
     */
    private PayOrder getPayOrder(String payNo) {
        PayOrder payOrder = payOrderMapper.selectByPayNo(payNo);
        if (payOrder == null) {
            throw new BizException(404, "支付单不存在");
        }
        return payOrder;
    }

    /**
     * 生成支付单号：PAY + yyyyMMddHHmmss + 4 位随机数
     *
     * @return 支付单号
     */
    private String generatePayNo() {
        String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        int random = ThreadLocalRandom.current().nextInt(1000, 10000);
        return "PAY" + time + random;
    }

    /**
     * 实体转标准支付状态响应
     *
     * @param payOrder    支付单
     * @param orderStatus 订单状态
     * @return 支付状态 VO
     */
    private PayStatusVO toVO(PayOrder payOrder, String orderStatus) {
        PayStatusVO vo = new PayStatusVO();
        vo.setPayNo(payOrder.getPayNo());
        vo.setOrderNo(payOrder.getOrderNo());
        vo.setAmount(payOrder.getAmount());
        vo.setPayStatus(payOrder.getPayStatus());
        vo.setPayType(payOrder.getPayType());
        vo.setPayTime(payOrder.getPayTime());
        vo.setNotifyCount(payOrder.getNotifyCount());
        vo.setOrderStatus(orderStatus);
        return vo;
    }
}
