package com.bookmarket.mapper;

import com.bookmarket.entity.ReturnOrder;
import org.apache.ibatis.annotations.*;

import java.util.List;

/**
 * 退货退款流水 Mapper（DAO 层）
 *
 * @author book-market
 */
@Mapper
public interface ReturnOrderMapper {

    /**
     * 新增退货退款申请单
     *
     * @param order 退货单实体
     * @return 影响行数
     */
    @Insert("INSERT INTO return_order(return_no, order_id, order_no, user_id, order_amount, reason, evidence_image, status) " +
            "VALUES(#{returnNo}, #{orderId}, #{orderNo}, #{userId}, #{orderAmount}, #{reason}, #{evidenceImage}, #{status})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(ReturnOrder order);

    /**
     * 按退货单ID查询
     *
     * @param id 退货单ID
     * @return 退货单（不存在返回 null）
     */
    @Select("SELECT * FROM return_order WHERE id = #{id}")
    ReturnOrder selectById(@Param("id") Long id);

    /**
     * 按原订单ID查询退货单（一单一退，防重复申请）
     *
     * @param orderId 原订单ID
     * @return 退货单（不存在返回 null）
     */
    @Select("SELECT * FROM return_order WHERE order_id = #{orderId} ORDER BY id DESC LIMIT 1")
    ReturnOrder selectByOrderId(@Param("orderId") Long orderId);

    /**
     * 统计退货单总数（审核列表分页）
     *
     * @param status 状态过滤（可空=全部）
     * @return 总数
     */
    @Select("<script>SELECT COUNT(*) FROM return_order " +
            "<if test='status != null and status != \"\"'>WHERE status = #{status}</if></script>")
    long count(@Param("status") String status);

    /**
     * 分页查询退货单（按申请时间倒序，审核列表）
     *
     * @param status 状态过滤（可空=全部）
     * @param offset 偏移量
     * @param limit  每页条数
     * @return 退货单列表
     */
    @Select("<script>SELECT * FROM return_order " +
            "<if test='status != null and status != \"\"'>WHERE status = #{status}</if> " +
            "ORDER BY create_time DESC, id DESC LIMIT #{offset}, #{limit}</script>")
    List<ReturnOrder> selectPage(@Param("status") String status,
                                 @Param("offset") int offset, @Param("limit") int limit);

    /**
     * 统计用户的退货申请总数（我的退货分页用）
     *
     * @param userId 用户ID
     * @return 总数
     */
    @Select("SELECT COUNT(*) FROM return_order WHERE user_id = #{userId}")
    long countByUser(@Param("userId") Long userId);

    /**
     * 分页查询用户的退货申请（我的退货）
     *
     * @param userId 用户ID
     * @param offset 偏移量
     * @param limit  每页条数
     * @return 退货单列表
     */
    @Select("SELECT * FROM return_order WHERE user_id = #{userId} " +
            "ORDER BY create_time DESC, id DESC LIMIT #{offset}, #{limit}")
    List<ReturnOrder> selectPageByUser(@Param("userId") Long userId,
                                       @Param("offset") int offset, @Param("limit") int limit);

    /**
     * 审核退货单（条件更新：仅待审核状态可审核，防重复审核）
     *
     * @param id           退货单ID
     * @param status       审核结果状态（REFUNDED / REJECTED）
     * @param auditBy      审核人ID
     * @param auditByName  审核人名称
     * @param auditRemark  审核备注
     * @return 影响行数（0=已处理过）
     */
    @Update("UPDATE return_order SET status = #{status}, audit_by = #{auditBy}, audit_by_name = #{auditByName}, " +
            "audit_remark = #{auditRemark}, audit_time = NOW() WHERE id = #{id} AND status = 'PENDING'")
    int audit(@Param("id") Long id, @Param("status") String status, @Param("auditBy") Long auditBy,
              @Param("auditByName") String auditByName, @Param("auditRemark") String auditRemark);
}
