package com.bookmarket.service;

import com.bookmarket.dto.OrderSubmitForm;
import com.bookmarket.util.PageResult;
import com.bookmarket.vo.OrderDetailVO;

import java.util.List;

/**
 * 订单业务层接口
 *
 * <p>核心职责：提交订单（批量结算）——同一事务内完成「条件扣库存 +
 * 后端计算金额 + 订单主表/明细落库 + 清理购物车」，严格防止超卖。</p>
 *
 * @author book-market
 */
public interface OrderService {

    /**
     * 提交订单（购物车批量选中结算）
     *
     * <p>业务规则：</p>
     * <ul>
     *   <li>金额由后端按商品库内价格计算，前端传值不被信任；</li>
     *   <li>待结算购物车记录加行锁，并发重复提交幂等失败不重复下单；</li>
     *   <li>条件扣减库存（affectedRows=0 即库存不足，整体回滚）；</li>
     *   <li>订单主表 + 明细同事务落库，明细保存商品快照；</li>
     *   <li>成功后从购物车移除已结算记录。</li>
     * </ul>
     *
     * @param userId 用户ID
     * @param form   订单提交表单（勾选的购物车记录ID + 收货信息）
     * @return 生成的订单ID
     */
    Long submit(Long userId, OrderSubmitForm form);

    /**
     * 查询用户的全部订单（含明细，仅本人订单）
     *
     * @param userId 用户ID
     * @return 订单详情列表
     */
    List<OrderDetailVO> listByUser(Long userId);

    /**
     * 分页查询用户订单（含明细，仅本人订单，支持状态与关键词过滤）
     *
     * @param userId   用户ID
     * @param status   状态过滤（空=全部）
     * @param keyword  关键词过滤（空=不限，匹配订单号或商品名称）
     * @param page     页码（从 1 开始）
     * @param pageSize 每页条数
     * @return 订单分页结果
     */
    PageResult<OrderDetailVO> pageByUser(Long userId, String status, String keyword, int page, int pageSize);

    /**
     * 查询订单详情（仅本人可查，越权抛业务异常）
     *
     * @param userId  用户ID
     * @param orderId 订单ID
     * @return 订单详情
     */
    OrderDetailVO detail(Long userId, Long orderId);

    /**
     * 取消订单（仅待支付订单可取消）
     *
     * <p>业务规则：状态 SUBMITTED -> CANCELLED（条件更新防并发）；
     * 回增库存并回减销量（还原下单时的扣减）；发送站内消息通知。</p>
     *
     * @param userId  用户ID
     * @param orderId 订单ID
     */
    void cancel(Long userId, Long orderId);

    /**
     * 确认收货（仅已支付订单，订单完成）
     *
     * <p>业务规则：状态 PAID -> COMPLETED（条件更新防并发）；
     * 发送站内消息引导评价。</p>
     *
     * @param userId  用户ID
     * @param orderId 订单ID
     */
    void confirmReceive(Long userId, Long orderId);

    /**
     * 删除订单（仅已取消/已完成订单可删除）
     *
     * <p>业务规则：存在售后记录的订单不允许删除（防止售后数据悬空）；
     * 级联删除订单明细后删除主表。</p>
     *
     * @param userId  用户ID
     * @param orderId 订单ID
     */
    void deleteOrder(Long userId, Long orderId);

    /**
     * 再来一单（把订单内商品重新加入购物车）
     *
     * <p>业务规则：逐项校验商品在售且有库存，在售商品合并/加入购物车，
     * 下架或缺货商品跳过；返回成功与跳过数量。</p>
     *
     * @param userId  用户ID
     * @param orderId 订单ID
     * @return 结果（added 加入数 / skipped 跳过数）
     */
    java.util.Map<String, Integer> rebuy(Long userId, Long orderId);

    /**
     * 取消超时未支付订单（定时关单用）
     *
     * <p>业务规则：扫描创建时间早于「当前时间 - timeoutMinutes」且仍为
     * SUBMITTED 的订单，条件更新为 CANCELLED 并回增库存、回减销量。
     * 条件更新保证与用户手动取消、支付回调互斥：已支付或已取消的订单
     * 受影响行数为 0，直接跳过，不会误关已付款订单。</p>
     *
     * @param timeoutMinutes 超时时长（分钟）
     * @param batchSize      单批处理上限
     * @return 本次实际取消的订单数
     */
    int cancelExpired(int timeoutMinutes, int batchSize);
}
