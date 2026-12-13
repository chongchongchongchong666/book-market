package com.bookmarket.service.impl;

import com.bookmarket.entity.OrderInfo;
import com.bookmarket.entity.OrderItem;
import com.bookmarket.entity.ReturnOrder;
import com.bookmarket.entity.User;
import com.bookmarket.exception.BizException;
import com.bookmarket.mapper.BookGoodsMapper;
import com.bookmarket.mapper.OrderInfoMapper;
import com.bookmarket.mapper.OrderItemMapper;
import com.bookmarket.mapper.PayOrderMapper;
import com.bookmarket.mapper.ReturnOrderMapper;
import com.bookmarket.service.MessageService;
import com.bookmarket.service.ReturnService;
import com.bookmarket.util.PageResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 退货退款业务层实现类
 *
 * <p>核心链路：退货申请（原因+凭证）→ 流水管理员审核 → 审核通过自动退款
 * （支付单 REFUNDED + 订单 RETURNED + 库存回增 + 销量回减，同事务保证一致性）
 * → 退货退款流水记录留档。全部写操作条件更新防并发重复处理。</p>
 *
 * @author book-market
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReturnServiceImpl implements ReturnService {

    /** 退货流水 Mapper */
    private final ReturnOrderMapper returnMapper;

    /** 订单 Mapper */
    private final OrderInfoMapper orderMapper;

    /** 订单明细 Mapper */
    private final OrderItemMapper orderItemMapper;

    /** 支付单 Mapper（退款标记） */
    private final PayOrderMapper payOrderMapper;

    /** 商品 Mapper（库存回增/销量回减） */
    private final BookGoodsMapper goodsMapper;

    /** 站内消息业务层（售后审核结果通知） */
    private final MessageService messageService;

    /**
     * 提交退货退款申请
     *
     * @param orderId  订单ID
     * @param reason   退货原因
     * @param evidence 退货凭证图片地址
     * @param user     当前用户
     * @return 退货单实体
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public ReturnOrder apply(Long orderId, String reason, String evidence, User user) {
        // 1. 参数校验（原因必填 5~200 字）
        if (reason == null || reason.trim().length() < 5 || reason.trim().length() > 200) {
            throw new BizException(400, "退货原因长度须在 5~200 个字符之间");
        }
        // 2. 订单存在性 + 归属校验（商家/管理员不可代申请）
        OrderInfo order = orderMapper.selectById(orderId);
        if (order == null) {
            throw new BizException(404, "订单不存在");
        }
        if (!user.getId().equals(order.getUserId())) {
            throw new BizException(403, "仅可为本人订单申请退货");
        }
        // 3. 订单状态校验：仅已支付/已完成订单可申请退货
        if (!"PAID".equals(order.getStatus()) && !"COMPLETED".equals(order.getStatus())) {
            throw new BizException(400, "当前订单状态不支持退货（仅已支付/已完成的订单可申请）");
        }
        // 4. 防重复申请：同订单仅允许一笔有效退货单（被驳回后可重新申请）
        ReturnOrder exist = returnMapper.selectByOrderId(orderId);
        if (exist != null && !ReturnOrder.STATUS_REJECTED.equals(exist.getStatus())) {
            throw new BizException(400, "该订单已有退货申请在处理中，请勿重复提交");
        }
        // 5. 生成退货流水单（PENDING 待审核）
        ReturnOrder record = new ReturnOrder();
        record.setReturnNo("TH" + System.currentTimeMillis() + (int) (Math.random() * 900 + 100));
        record.setOrderId(order.getId());
        record.setOrderNo(order.getOrderNo());
        record.setUserId(user.getId());
        record.setOrderAmount(order.getTotalAmount());
        record.setReason(reason.trim());
        record.setEvidenceImage(evidence);
        record.setStatus(ReturnOrder.STATUS_PENDING);
        returnMapper.insert(record);
        log.info("退货申请已提交：returnNo={}, orderId={}, amount={}", record.getReturnNo(), orderId, order.getTotalAmount());
        return record;
    }

    /**
     * 审核退货申请（通过自动退款 / 驳回）
     *
     * @param returnId 退货单ID
     * @param approve  是否通过
     * @param remark   审核备注
     * @param operator 审核人（流水管理员）
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void audit(Long returnId, boolean approve, String remark, User operator) {
        ReturnOrder record = returnMapper.selectById(returnId);
        if (record == null) {
            throw new BizException(404, "退货单不存在");
        }
        if (!ReturnOrder.STATUS_PENDING.equals(record.getStatus())) {
            throw new BizException(400, "该退货单已处理，请勿重复审核");
        }
        if (remark != null && remark.length() > 200) {
            throw new BizException(400, "审核备注不能超过 200 个字符");
        }
        String targetStatus = approve ? ReturnOrder.STATUS_REFUNDED : ReturnOrder.STATUS_REJECTED;
        // 1. 条件更新审核结果（仅 PENDING 可流转，防并发重复审核）
        int updated = returnMapper.audit(returnId, targetStatus, operator.getId(),
                operator.getNickname() != null ? operator.getNickname() : operator.getUsername(), remark);
        if (updated == 0) {
            throw new BizException(400, "该退货单已被处理，请刷新后查看最新状态");
        }
        if (!approve) {
            // 驳回：站内消息通知申请人
            messageService.send(record.getUserId(), "退货申请被驳回",
                    String.format("订单 %s 的退货申请未通过审核。%s", record.getOrderNo(),
                            remark == null || remark.isBlank() ? "" : "审核备注：" + remark),
                    "RETURN", record.getOrderId());
            log.info("退货申请已驳回：returnNo={}, 审核人={}", record.getReturnNo(), operator.getUsername());
            return;
        }
        // 2. 审核通过 -> 自动退款：支付单置 REFUNDED（条件更新，未支付单跳过）
        //    影响行数为 0 说明支付单不存在或未支付/已退款，属于数据异常：
        //    抛异常整体回滚，避免「订单标记已退货但实际没退款」的账实不符
        int refunded = payOrderMapper.markRefunded(record.getOrderId());
        if (refunded == 0) {
            log.error("退货退款异常：支付单不存在或非已支付状态，returnNo={}, orderId={}",
                    record.getReturnNo(), record.getOrderId());
            throw new BizException(400, "该订单未找到可退款的支付记录，请联系管理员核实");
        }
        // 3. 订单状态联动：置 RETURNED（退货完成）
        //    条件更新：仅 PAID / COMPLETED 可流转。订单若已被取消，
        //    不得强行改成已退货（否则与已发出的「订单已取消」消息矛盾）
        int statusUpdated = orderMapper.updateStatusFromEither(record.getOrderId(), "RETURNED", "PAID", "COMPLETED");
        if (statusUpdated == 0) {
            log.warn("退货审核被拒绝：订单状态不在可退范围内，orderId={}", record.getOrderId());
            throw new BizException(400, "订单当前状态不支持退货退款，请刷新后查看");
        }
        // 4. 库存回增 + 销量回减（订单明细逐项处理，统计口径实时一致）
        List<OrderItem> items = orderItemMapper.selectByOrderId(record.getOrderId());
        for (OrderItem item : items) {
            goodsMapper.increaseStock(item.getGoodsId(), item.getCount());
            goodsMapper.decreaseSales(item.getGoodsId(), item.getCount());
        }
        // 5. 站内消息通知：退款完成
        messageService.send(record.getUserId(), "退货退款已完成",
                String.format("订单 %s 的退货申请已审核通过，退款 ¥%s 已原路退回。", record.getOrderNo(), record.getOrderAmount()),
                "RETURN", record.getOrderId());
        log.info("退货退款完成：returnNo={}, orderId={}, refund={}, 审核人={}",
                record.getReturnNo(), record.getOrderId(), record.getOrderAmount(), operator.getUsername());
    }

    /**
     * 分页查询退货流水（审核列表）
     *
     * @param status   状态过滤
     * @param page     页码
     * @param pageSize 每页条数
     * @return 分页结果
     */
    @Override
    public PageResult<ReturnOrder> listPage(String status, int page, int pageSize) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(50, Math.max(1, pageSize));
        long total = returnMapper.count(status);
        List<ReturnOrder> list = returnMapper.selectPage(status, (safePage - 1) * safeSize, safeSize);
        return new PageResult<>(safePage, safeSize, total, list);
    }

    /**
     * 分页查询用户的退货申请
     *
     * @param userId   用户ID
     * @param page     页码
     * @param pageSize 每页条数
     * @return 分页结果
     */
    @Override
    public PageResult<ReturnOrder> listByUser(Long userId, int page, int pageSize) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(50, Math.max(1, pageSize));
        // 总数必须走 COUNT 查询：历史缺陷用 list.size() 当总数，
        // 导致每页 total 都等于当前页条数，前端分页器永远只显示 1 页
        long total = returnMapper.countByUser(userId);
        List<ReturnOrder> list = returnMapper.selectPageByUser(userId, (safePage - 1) * safeSize, safeSize);
        return new PageResult<>(safePage, safeSize, total, list);
    }
}
