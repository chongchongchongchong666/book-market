package com.bookmarket.mapper;

import com.bookmarket.entity.OrderItem;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 订单明细 Mapper（DAO 层）
 *
 * @author book-market
 */
@Mapper
public interface OrderItemMapper {

    /**
     * 批量插入订单明细（同一订单的多个商品）
     *
     * @param items 明细列表
     * @return 影响行数
     */
    @Insert("<script>INSERT INTO order_item(order_id, goods_id, goods_name, cover_image, price, count) VALUES " +
            "<foreach collection='items' item='it' separator=','>" +
            "(#{it.orderId}, #{it.goodsId}, #{it.goodsName}, #{it.coverImage}, #{it.price}, #{it.count})" +
            "</foreach></script>")
    int batchInsert(@Param("items") List<OrderItem> items);

    /**
     * 查询订单的全部明细
     *
     * @param orderId 订单ID
     * @return 明细列表
     */
    @Select("SELECT * FROM order_item WHERE order_id = #{orderId}")
    List<OrderItem> selectByOrderId(@Param("orderId") Long orderId);

    /**
     * 批量查询多个订单的明细（订单列表用，消除 N+1 查询）
     *
     * @param orderIds 订单ID列表
     * @return 明细列表（调用方按 orderId 分组）
     */
    @Select("<script>SELECT * FROM order_item WHERE order_id IN " +
            "<foreach collection='orderIds' item='oid' open='(' separator=',' close=')'>#{oid}</foreach>" +
            "</script>")
    List<OrderItem> selectByOrderIds(@Param("orderIds") List<Long> orderIds);

    /**
     * 删除订单的全部明细（删除订单时级联清理）
     *
     * @param orderId 订单ID
     * @return 影响行数
     */
    @Delete("DELETE FROM order_item WHERE order_id = #{orderId}")
    int deleteByOrderId(@Param("orderId") Long orderId);
}
