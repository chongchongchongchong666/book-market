package com.bookmarket.mapper;

import com.bookmarket.entity.PayOrder;
import org.apache.ibatis.annotations.*;

/**
 * 支付单 Mapper（DAO 层）
 *
 * @author book-market
 */
@Mapper
public interface PayOrderMapper {

    /**
     * 新增支付单
     *
     * @param payOrder 支付单
     * @return 影响行数
     */
    @Insert("INSERT INTO pay_order(pay_no, order_id, order_no, amount, pay_type, pay_status, notify_count) " +
            "VALUES(#{payNo}, #{orderId}, #{orderNo}, #{amount}, #{payType}, #{payStatus}, #{notifyCount})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(PayOrder payOrder);

    /**
     * 按支付单号查询
     *
     * @param payNo 支付单号
     * @return 支付单
     */
    @Select("SELECT * FROM pay_order WHERE pay_no = #{payNo}")
    PayOrder selectByPayNo(@Param("payNo") String payNo);

    /**
     * 按业务订单ID查询支付单（一个订单一个支付单）
     *
     * @param orderId 业务订单ID
     * @return 支付单（不存在返回 null）
     */
    @Select("SELECT * FROM pay_order WHERE order_id = #{orderId}")
    PayOrder selectByOrderId(@Param("orderId") Long orderId);

    /**
     * 更新支付单状态为已支付（条件更新：仅未支付时成功，防重复处理）
     *
     * <p>pay_type 用 COALESCE 兜底：入参为空时保留支付单原有支付方式，
     * 避免「回调链路未携带支付方式」把首次支付写入的渠道覆盖成 NULL。</p>
     *
     * @param payNo   支付单号
     * @param payType 支付方式（可空，空则保留原值）
     * @return 影响行数（0 表示已是已支付状态）
     */
    @Update("UPDATE pay_order SET pay_status = 'PAID', pay_type = COALESCE(#{payType}, pay_type), pay_time = NOW() " +
            "WHERE pay_no = #{payNo} AND pay_status = 'UNPAID'")
    int markPaid(@Param("payNo") String payNo, @Param("payType") String payType);

    /**
     * 退款标记（退货审核通过自动触发，条件更新防重复退款）
     *
     * @param orderId 业务订单ID
     * @return 影响行数（0=未支付或已退款）
     */
    @Update("UPDATE pay_order SET pay_status = 'REFUNDED' WHERE order_id = #{orderId} AND pay_status = 'PAID'")
    int markRefunded(@Param("orderId") Long orderId);

    /**
     * 累加回调通知次数（重复通知留痕）
     *
     * @param payNo 支付单号
     * @return 影响行数
     */
    @Update("UPDATE pay_order SET notify_count = notify_count + 1 WHERE pay_no = #{payNo}")
    int increaseNotifyCount(@Param("payNo") String payNo);
}
