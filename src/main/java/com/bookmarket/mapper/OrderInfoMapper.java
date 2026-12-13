package com.bookmarket.mapper;

import com.bookmarket.entity.OrderInfo;
import org.apache.ibatis.annotations.*;

import java.util.List;

/**
 * 订单主表 Mapper（DAO 层）
 *
 * @author book-market
 */
@Mapper
public interface OrderInfoMapper {

    /**
     * 新增订单主表记录
     *
     * @param order 订单实体
     * @return 影响行数
     */
    @Insert("INSERT INTO order_info(order_no, user_id, total_amount, status, receiver_name, receiver_phone, receiver_address) " +
            "VALUES(#{orderNo}, #{userId}, #{totalAmount}, #{status}, #{receiverName}, #{receiverPhone}, #{receiverAddress})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(OrderInfo order);

    /**
     * 按订单ID查询（仅本人订单，数据隔离由 SQL 保证）
     *
     * @param id     订单ID
     * @param userId 下单用户ID
     * @return 订单实体
     */
    @Select("SELECT * FROM order_info WHERE id = #{id} AND user_id = #{userId}")
    OrderInfo selectByIdAndUserId(@Param("id") Long id, @Param("userId") Long userId);

    /**
     * 按订单ID查询（退货审核等后台链路用，不校验归属）
     *
     * @param id 订单ID
     * @return 订单实体（不存在返回 null）
     */
    @Select("SELECT * FROM order_info WHERE id = #{id}")
    OrderInfo selectById(@Param("id") Long id);

    /**
     * 按订单号查询
     *
     * @param orderNo 订单号
     * @return 订单实体
     */
    @Select("SELECT * FROM order_info WHERE order_no = #{orderNo}")
    OrderInfo selectByOrderNo(@Param("orderNo") String orderNo);

    /**
     * 更新订单状态（状态流转时同步刷新 update_time）
     *
     * @param id     订单ID
     * @param status 目标状态
     * @return 影响行数
     */
    @Update("UPDATE order_info SET status = #{status}, update_time = CURRENT_TIMESTAMP WHERE id = #{id}")
    int updateStatus(@Param("id") Long id, @Param("status") String status);

    /**
     * 条件更新订单状态（防并发状态流转冲突）
     *
     * <p>仅当前状态为 fromStatus 时更新为 toStatus；受影响行数为 0
     * 即状态已被其他请求变更，调用方应提示用户刷新。</p>
     *
     * @param id         订单ID
     * @param fromStatus 期望的当前状态
     * @param toStatus   目标状态
     * @return 影响行数（0 表示状态已变化）
     */
    @Update("UPDATE order_info SET status = #{toStatus}, update_time = CURRENT_TIMESTAMP " +
            "WHERE id = #{id} AND status = #{fromStatus}")
    int updateStatusFrom(@Param("id") Long id, @Param("fromStatus") String fromStatus,
                         @Param("toStatus") String toStatus);

    /**
     * 条件更新订单状态（多来源状态白名单，退货退款审核用）
     *
     * <p>仅当订单处于允许流转的来源状态之一时才更新，防止把已取消等
     * 非法状态强行改成已退货，造成状态机错乱与消息文案矛盾。</p>
     *
     * @param id          订单ID
     * @param toStatus    目标状态（RETURNED）
     * @param fromStatus1 允许的来源状态 1（PAID）
     * @param fromStatus2 允许的来源状态 2（COMPLETED）
     * @return 影响行数（0 表示订单状态不在白名单内）
     */
    @Update("UPDATE order_info SET status = #{toStatus}, update_time = CURRENT_TIMESTAMP " +
            "WHERE id = #{id} AND status IN (#{fromStatus1}, #{fromStatus2})")
    int updateStatusFromEither(@Param("id") Long id, @Param("toStatus") String toStatus,
                               @Param("fromStatus1") String fromStatus1, @Param("fromStatus2") String fromStatus2);

    /**
     * 支付成功：更新订单状态并落支付时间（订单生命周期追溯）
     *
     * <p>条件更新：仅当订单仍处于 fromStatus 时才生效。受影响行数为 0
     * 说明订单已被并发取消/流转，调用方必须回滚，不得把非待支付订单改成已支付。</p>
     *
     * @param id         订单ID
     * @param fromStatus 期望的当前状态（SUBMITTED）
     * @param status     目标状态（PAID）
     * @param payTime    支付成功时间
     * @return 影响行数（0 表示订单状态已变化）
     */
    @Update("UPDATE order_info SET status = #{status}, pay_time = #{payTime}, update_time = CURRENT_TIMESTAMP " +
            "WHERE id = #{id} AND status = #{fromStatus}")
    int updatePaidFrom(@Param("id") Long id, @Param("fromStatus") String fromStatus,
                       @Param("status") String status, @Param("payTime") java.time.LocalDateTime payTime);

    /**
     * 查询超时未支付订单（定时关单扫描用）
     *
     * @param deadline 超时截止时间（早于该时间创建的待支付订单）
     * @param limit    单批处理上限
     * @return 超时待支付订单列表
     */
    @Select("SELECT * FROM order_info WHERE status = 'SUBMITTED' AND create_time < #{deadline} " +
            "ORDER BY create_time ASC LIMIT #{limit}")
    List<OrderInfo> selectExpiredSubmitted(@Param("deadline") java.time.LocalDateTime deadline,
                                           @Param("limit") int limit);

    /**
     * 查询用户的全部订单（按下单时间倒序，仅本人订单）
     * 大数据量防御：LIMIT 500 上限，配合 idx_user_time 索引保证列表响应稳定
     *
     * @param userId 用户ID
     * @return 订单列表
     */
    @Select("SELECT * FROM order_info WHERE user_id = #{userId} ORDER BY create_time DESC LIMIT 500")
    List<OrderInfo> selectByUserId(@Param("userId") Long userId);

    /**
     * 分页查询用户订单（按下单时间倒序，仅本人订单）
     *
     * @param userId  用户ID
     * @param status  状态过滤（可空=全部）
     * @param keyword 关键词过滤（可空=不限，匹配订单号或订单内商品名称）
     * @param offset  偏移量
     * @param limit   每页条数
     * @return 当前页订单列表
     */
    @Select("<script>SELECT * FROM order_info WHERE user_id = #{userId} " +
            "<if test='status != null and status != \"\"'>AND status = #{status}</if> " +
            "<if test='keyword != null and keyword != \"\"'>AND (order_no LIKE CONCAT('%', #{keyword}, '%') " +
            "OR EXISTS (SELECT 1 FROM order_item oi WHERE oi.order_id = order_info.id " +
            "AND oi.goods_name LIKE CONCAT('%', #{keyword}, '%')))</if> " +
            "ORDER BY create_time DESC, id DESC LIMIT #{offset}, #{limit}</script>")
    List<OrderInfo> selectPageByUser(@Param("userId") Long userId, @Param("status") String status,
                                     @Param("keyword") String keyword,
                                     @Param("offset") int offset, @Param("limit") int limit);

    /**
     * 统计用户订单总数（我的订单分页，支持状态与关键词过滤）
     *
     * @param userId  用户ID
     * @param status  状态过滤（可空=全部）
     * @param keyword 关键词过滤（可空=不限）
     * @return 订单总数
     */
    @Select("<script>SELECT COUNT(*) FROM order_info WHERE user_id = #{userId} " +
            "<if test='status != null and status != \"\"'>AND status = #{status}</if> " +
            "<if test='keyword != null and keyword != \"\"'>AND (order_no LIKE CONCAT('%', #{keyword}, '%') " +
            "OR EXISTS (SELECT 1 FROM order_item oi WHERE oi.order_id = order_info.id " +
            "AND oi.goods_name LIKE CONCAT('%', #{keyword}, '%')))</if></script>")
    long countByUser(@Param("userId") Long userId, @Param("status") String status,
                     @Param("keyword") String keyword);

    /**
     * 删除订单主表记录（仅本人，删除前 Service 层校验状态与售后记录）
     *
     * @param id     订单ID
     * @param userId 下单用户ID
     * @return 影响行数
     */
    @Delete("DELETE FROM order_info WHERE id = #{id} AND user_id = #{userId}")
    int deleteById(@Param("id") Long id, @Param("userId") Long userId);
}
