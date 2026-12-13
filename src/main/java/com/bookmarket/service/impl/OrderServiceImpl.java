package com.bookmarket.service.impl;

import com.bookmarket.dto.OrderSubmitForm;
import com.bookmarket.entity.BookGoods;
import com.bookmarket.entity.CartItem;
import com.bookmarket.entity.OrderInfo;
import com.bookmarket.entity.OrderItem;
import com.bookmarket.exception.BizException;
import com.bookmarket.mapper.BookGoodsMapper;
import com.bookmarket.mapper.CartItemMapper;
import com.bookmarket.mapper.OrderInfoMapper;
import com.bookmarket.mapper.OrderItemMapper;
import com.bookmarket.mapper.ReturnOrderMapper;
import com.bookmarket.service.MessageService;
import com.bookmarket.service.OrderService;
import com.bookmarket.util.PageResult;
import com.bookmarket.vo.OrderDetailVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 订单业务层实现类
 *
 * <p>核心方法 {@link #submit} 在同一事务内完成：
 * 条件扣减库存（防超卖）→ 后端计算金额 → 订单主表 + 明细落库 → 清理购物车。
 * 任一步失败整体回滚，保证数据一致性。</p>
 *
 * @author book-market
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderServiceImpl implements OrderService {

    /** 订单主表 Mapper */
    private final OrderInfoMapper orderInfoMapper;

    /** 订单明细 Mapper */
    private final OrderItemMapper orderItemMapper;

    /** 商品 Mapper（条件扣库存） */
    private final BookGoodsMapper goodsMapper;

    /** 购物车 Mapper（结算后清理 / 再来一单回加） */
    private final CartItemMapper cartItemMapper;

    /** 退货单 Mapper（删除订单前校验售后记录，防售后数据悬空） */
    private final ReturnOrderMapper returnOrderMapper;

    /** 站内消息业务层（订单生命周期通知） */
    private final MessageService messageService;

    /** 订单状态常量：已提交（待支付） */
    private static final String STATUS_SUBMITTED = "SUBMITTED";

    /** 订单状态常量：已支付（待收货） */
    private static final String STATUS_PAID = "PAID";

    /** 订单状态常量：已完成（确认收货后） */
    private static final String STATUS_COMPLETED = "COMPLETED";

    /** 订单状态常量：已取消 */
    private static final String STATUS_CANCELLED = "CANCELLED";

    /**
     * 提交订单（购物车批量选中结算）
     *
     * @param userId 用户ID
     * @param form   订单提交表单
     * @return 生成的订单ID
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long submit(Long userId, OrderSubmitForm form) {
        // ========== 1. 批量加行锁取出待结算购物车记录（防并发重复下单） ==========
        // 去重：防止同一记录重复提交导致重复扣库存
        List<Long> cartItemIds = form.getCartItemIds().stream().distinct().toList();
        List<CartItem> locked = cartItemMapper.selectByIdsForUpdate(cartItemIds);
        Map<Long, CartItem> lockedMap = locked.stream()
                .collect(Collectors.toMap(CartItem::getId, Function.identity()));
        List<CartItem> cartItems = new ArrayList<>();
        for (Long cartItemId : cartItemIds) {
            CartItem item = lockedMap.get(cartItemId);
            if (item == null) {
                // 记录已不存在：已被并发请求结算或被移除，幂等失败不重复下单
                throw new BizException(404, "购物车记录不存在，请刷新后重试");
            }
            if (!userId.equals(item.getUserId())) {
                throw new BizException(403, "无权结算他人的购物车商品");
            }
            cartItems.add(item);
        }

        // ========== 2. 批量查询商品，逐项校验上架状态与库存 ==========
        List<Long> goodsIds = cartItems.stream().map(CartItem::getGoodsId).distinct().collect(Collectors.toList());
        Map<Long, BookGoods> goodsMap = goodsMapper.selectByIds(goodsIds).stream()
                .collect(Collectors.toMap(BookGoods::getId, Function.identity()));
        for (CartItem item : cartItems) {
            BookGoods goods = goodsMap.get(item.getGoodsId());
            if (goods == null) {
                throw new BizException(404, "商品已删除，无法结算：" + item.getGoodsId());
            }
            if (goods.getStatus() == null || goods.getStatus() != 1) {
                throw new BizException(400, "商品「" + goods.getName() + "」已下架，请移出购物车");
            }
            if (goods.getStock() < item.getCount()) {
                throw new BizException(400, "商品「" + goods.getName() + "」库存不足，当前库存 " + goods.getStock() + " 本");
            }
        }

        // ========== 3. 条件扣减库存（防超卖核心：affectedRows=0 即失败回滚） ==========
        // 按商品ID升序加锁，避免多商品并发下单时交叉等待造成死锁
        List<CartItem> deductOrder = new ArrayList<>(cartItems);
        deductOrder.sort(Comparator.comparing(CartItem::getGoodsId));
        for (CartItem item : deductOrder) {
            int affected = goodsMapper.deductStock(item.getGoodsId(), item.getCount());
            if (affected == 0) {
                // 抛出运行时异常触发事务回滚，所有已扣库存一并还原
                throw new BizException(400, "商品「" + goodsMap.get(item.getGoodsId()).getName()
                        + "」库存不足，下单失败");
            }
        }

        // ========== 4. 后端计算订单金额（前端传值不被信任） ==========
        BigDecimal totalAmount = BigDecimal.ZERO;
        List<OrderItem> orderItems = new ArrayList<>();
        for (CartItem item : cartItems) {
            BookGoods goods = goodsMap.get(item.getGoodsId());
            // 单价取商品库内价格，小计 = 单价 × 数量
            BigDecimal subtotal = goods.getPrice().multiply(BigDecimal.valueOf(item.getCount()));
            totalAmount = totalAmount.add(subtotal);
            // 组装订单明细（商品名称/封面/成交价快照）
            OrderItem orderItem = new OrderItem();
            orderItem.setGoodsId(goods.getId());
            orderItem.setGoodsName(goods.getName());
            orderItem.setCoverImage(goods.getCoverImage());
            orderItem.setPrice(goods.getPrice());
            orderItem.setCount(item.getCount());
            orderItems.add(orderItem);
        }

        // ========== 5. 订单主表落库 ==========
        OrderInfo order = new OrderInfo();
        order.setOrderNo(generateOrderNo());
        order.setUserId(userId);
        order.setTotalAmount(totalAmount);
        order.setStatus(STATUS_SUBMITTED);
        order.setReceiverName(form.getReceiverName());
        order.setReceiverPhone(form.getReceiverPhone());
        order.setReceiverAddress(form.getReceiverAddress());
        orderInfoMapper.insert(order);

        // ========== 6. 订单明细批量落库 ==========
        orderItems.forEach(it -> it.setOrderId(order.getId()));
        orderItemMapper.batchInsert(orderItems);

        // ========== 7. 清理购物车已结算记录 ==========
        cartItemMapper.deleteByIds(cartItemIds);

        // ========== 8. 下单成功站内通知 ==========
        messageService.send(userId, "下单成功",
                String.format("订单 %s 提交成功，应付金额 ¥%s，请尽快完成支付。", order.getOrderNo(), totalAmount),
                "ORDER", order.getId());

        log.info("订单提交成功：orderNo={}, userId={}, totalAmount={}, itemCount={}",
                order.getOrderNo(), userId, totalAmount, orderItems.size());
        return order.getId();
    }

    /**
     * 查询用户的全部订单（含明细，仅本人订单）
     *
     * <p>明细一次性批量查询后按订单分组，避免逐单查询的 N+1 问题。</p>
     *
     * @param userId 用户ID
     * @return 订单详情列表
     */
    @Override
    public List<OrderDetailVO> listByUser(Long userId) {
        List<OrderInfo> orders = orderInfoMapper.selectByUserId(userId);
        return attachItems(orders);
    }

    /**
     * 分页查询用户订单（含明细，仅本人订单，支持状态与关键词过滤）
     *
     * @param userId   用户ID
     * @param status   状态过滤（空=全部）
     * @param keyword  关键词过滤（空=不限）
     * @param page     页码（从 1 开始）
     * @param pageSize 每页条数
     * @return 订单分页结果
     */
    @Override
    public PageResult<OrderDetailVO> pageByUser(Long userId, String status, String keyword,
                                                int page, int pageSize) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(50, Math.max(1, pageSize));
        String safeKeyword = keyword == null || keyword.isBlank() ? null : keyword.trim();
        long total = orderInfoMapper.countByUser(userId, status, safeKeyword);
        List<OrderInfo> orders = orderInfoMapper.selectPageByUser(userId, status, safeKeyword,
                (safePage - 1) * safeSize, safeSize);
        return new PageResult<>(safePage, safeSize, total, attachItems(orders));
    }

    /**
     * 批量装配订单明细（一次查询 + 分组，消除 N+1）
     *
     * @param orders 订单主表列表
     * @return 订单详情列表（保持主表顺序）
     */
    private List<OrderDetailVO> attachItems(List<OrderInfo> orders) {
        List<OrderDetailVO> result = new ArrayList<>();
        if (orders == null || orders.isEmpty()) {
            return result;
        }
        List<Long> orderIds = orders.stream().map(OrderInfo::getId).collect(Collectors.toList());
        Map<Long, List<OrderItem>> itemMap = orderItemMapper.selectByOrderIds(orderIds).stream()
                .collect(Collectors.groupingBy(OrderItem::getOrderId));
        for (OrderInfo order : orders) {
            OrderDetailVO vo = new OrderDetailVO();
            vo.setOrder(order);
            vo.setItems(itemMap.getOrDefault(order.getId(), new ArrayList<>()));
            result.add(vo);
        }
        return result;
    }

    /**
     * 查询订单详情（仅本人可查）
     *
     * @param userId  用户ID
     * @param orderId 订单ID
     * @return 订单详情
     */
    @Override
    public OrderDetailVO detail(Long userId, Long orderId) {
        // 数据隔离：SQL 层按 user_id 过滤，越权查询返回 404
        OrderInfo order = orderInfoMapper.selectByIdAndUserId(orderId, userId);
        if (order == null) {
            throw new BizException(404, "订单不存在或无权查看");
        }
        OrderDetailVO vo = new OrderDetailVO();
        vo.setOrder(order);
        vo.setItems(orderItemMapper.selectByOrderId(orderId));
        return vo;
    }

    /* ==================== 订单全链路服务（个人用户端） ==================== */

    /**
     * 取消订单（仅待支付订单）
     *
     * <p>同一事务内：条件更新状态（防并发）→ 回增库存并回减销量 → 站内消息通知。</p>
     *
     * @param userId  用户ID
     * @param orderId 订单ID
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancel(Long userId, Long orderId) {
        OrderInfo order = requireOwnedOrder(userId, orderId);
        // 仅待支付订单可取消（已支付走退货退款流程）
        if (!STATUS_SUBMITTED.equals(order.getStatus())) {
            throw new BizException(400, "仅待支付的订单可以取消");
        }
        // 条件更新：状态被并发变更时提示刷新
        int affected = orderInfoMapper.updateStatusFrom(orderId, STATUS_SUBMITTED, STATUS_CANCELLED);
        if (affected == 0) {
            throw new BizException(400, "订单状态已变化，请刷新后重试");
        }
        // 还原下单时的库存扣减与销量累计
        for (OrderItem item : orderItemMapper.selectByOrderId(orderId)) {
            goodsMapper.increaseStock(item.getGoodsId(), item.getCount());
            goodsMapper.decreaseSales(item.getGoodsId(), item.getCount());
        }
        messageService.send(userId, "订单已取消",
                String.format("订单 %s 已取消，库存已返还。", order.getOrderNo()), "ORDER", orderId);
        log.info("订单已取消：orderNo={}, userId={}", order.getOrderNo(), userId);
    }

    /**
     * 确认收货（仅已支付订单，订单完成）
     *
     * @param userId  用户ID
     * @param orderId 订单ID
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmReceive(Long userId, Long orderId) {
        OrderInfo order = requireOwnedOrder(userId, orderId);
        // 仅已支付（待收货）订单可确认收货
        if (!STATUS_PAID.equals(order.getStatus())) {
            throw new BizException(400, "仅已支付的订单可以确认收货");
        }
        // 条件更新：PAID -> COMPLETED
        int affected = orderInfoMapper.updateStatusFrom(orderId, STATUS_PAID, STATUS_COMPLETED);
        if (affected == 0) {
            throw new BizException(400, "订单状态已变化，请刷新后重试");
        }
        // 站内消息引导评价
        messageService.send(userId, "交易完成",
                String.format("订单 %s 已确认收货，欢迎对购买的图书发表评价。", order.getOrderNo()), "ORDER", orderId);
        log.info("确认收货：orderNo={}, userId={}", order.getOrderNo(), userId);
    }

    /**
     * 删除订单（仅已取消/已完成订单）
     *
     * <p>存在售后记录的订单不允许删除；级联删除明细后删除主表。</p>
     *
     * @param userId  用户ID
     * @param orderId 订单ID
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteOrder(Long userId, Long orderId) {
        OrderInfo order = requireOwnedOrder(userId, orderId);
        // 仅终态订单可删除
        if (!STATUS_CANCELLED.equals(order.getStatus()) && !STATUS_COMPLETED.equals(order.getStatus())) {
            throw new BizException(400, "仅已取消或已完成的订单可以删除");
        }
        // 有售后记录的订单不允许删除，防止售后数据悬空
        if (returnOrderMapper.selectByOrderId(orderId) != null) {
            throw new BizException(400, "该订单存在售后记录，请联系客服处理后再删除");
        }
        orderItemMapper.deleteByOrderId(orderId);
        orderInfoMapper.deleteById(orderId, userId);
        log.info("订单已删除：orderNo={}, userId={}", order.getOrderNo(), userId);
    }

    /**
     * 再来一单（订单商品重新加入购物车）
     *
     * @param userId  用户ID
     * @param orderId 订单ID
     * @return 结果（added 加入数 / skipped 跳过数）
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Integer> rebuy(Long userId, Long orderId) {
        OrderInfo order = requireOwnedOrder(userId, orderId);
        List<OrderItem> items = orderItemMapper.selectByOrderId(orderId);
        if (items.isEmpty()) {
            throw new BizException(404, "订单没有商品，无法再来一单");
        }
        int added = 0;
        int skipped = 0;
        for (OrderItem item : items) {
            BookGoods goods = goodsMapper.selectById(item.getGoodsId());
            // 跳过已删除/下架/无库存商品（与主流电商「部分商品已失效」提示一致）
            if (goods == null || goods.getIsDeleted() == 1 || goods.getStatus() == null || goods.getStatus() != 1
                    || goods.getStock() <= 0) {
                skipped++;
                continue;
            }
            int want = Math.min(item.getCount(), goods.getStock());
            CartItem exist = cartItemMapper.selectByUserIdAndGoodsId(userId, goods.getId());
            if (exist != null) {
                // 已在购物车：合并数量并封顶库存
                cartItemMapper.updateCount(exist.getId(), Math.min(exist.getCount() + want, goods.getStock()));
            } else {
                CartItem cartItem = new CartItem();
                cartItem.setUserId(userId);
                cartItem.setGoodsId(goods.getId());
                cartItem.setCount(want);
                cartItem.setChecked(1);
                cartItemMapper.insert(cartItem);
            }
            added++;
        }
        log.info("再来一单：orderId={}, added={}, skipped={}", orderId, added, skipped);
        return Map.of("added", added, "skipped", skipped);
    }

    /**
     * 取消超时未支付订单（定时关单）
     *
     * <p>每张订单独立条件更新：SUBMITTED -> CANCELLED。受影响行数为 0 说明
     * 订单已被用户手动取消或已完成支付，直接跳过——这是与支付回调互斥的关键，
     * 绝不会把已付款订单误关。</p>
     *
     * @param timeoutMinutes 超时时长（分钟）
     * @param batchSize      单批处理上限
     * @return 本次实际取消的订单数
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public int cancelExpired(int timeoutMinutes, int batchSize) {
        int safeTimeout = Math.max(1, timeoutMinutes);
        int safeBatch = Math.min(200, Math.max(1, batchSize));
        LocalDateTime deadline = LocalDateTime.now().minusMinutes(safeTimeout);
        List<OrderInfo> expired = orderInfoMapper.selectExpiredSubmitted(deadline, safeBatch);
        int cancelled = 0;
        for (OrderInfo order : expired) {
            // 条件更新：仅仍为 SUBMITTED 时生效，与支付回调的 updatePaidFrom 互斥
            int affected = orderInfoMapper.updateStatusFrom(order.getId(), STATUS_SUBMITTED, STATUS_CANCELLED);
            if (affected == 0) {
                // 已被手动取消或已支付：跳过，不动库存
                continue;
            }
            for (OrderItem item : orderItemMapper.selectByOrderId(order.getId())) {
                goodsMapper.increaseStock(item.getGoodsId(), item.getCount());
                goodsMapper.decreaseSales(item.getGoodsId(), item.getCount());
            }
            messageService.send(order.getUserId(), "订单已自动关闭",
                    String.format("订单 %s 超过 %d 分钟未支付，已自动关闭，库存已返还。",
                            order.getOrderNo(), safeTimeout), "ORDER", order.getId());
            cancelled++;
        }
        if (cancelled > 0) {
            log.info("超时未支付订单自动关闭：扫描 {} 单，实际取消 {} 单（超时阈值 {} 分钟）",
                    expired.size(), cancelled, safeTimeout);
        }
        return cancelled;
    }

    /* ==================== 私有辅助方法 ==================== */
    /**
     * 校验订单归属（仅本人订单，越权返回 404）
     *
     * @param userId  用户ID
     * @param orderId 订单ID
     * @return 本人订单实体
     */
    private OrderInfo requireOwnedOrder(Long userId, Long orderId) {
        OrderInfo order = orderInfoMapper.selectByIdAndUserId(orderId, userId);
        if (order == null) {
            throw new BizException(404, "订单不存在或无权操作");
        }
        return order;
    }

    /**
     * 生成唯一订单号：BK + yyyyMMddHHmmss + 6位随机数
     *
     * <p>随机位由 4 位扩至 6 位，降低同秒并发撞 uk_order_no 唯一索引的概率
     * （撞索引时由全局异常处理器返回 409 友好提示，而非 500）。</p>
     *
     * @return 订单号
     */
    private String generateOrderNo() {
        String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        int random = ThreadLocalRandom.current().nextInt(100000, 1000000);
        return "BK" + time + random;
    }
}
