package com.bookmarket.mapper;

import com.bookmarket.entity.GoodsOperateLog;
import org.apache.ibatis.annotations.*;

import java.util.List;

/**
 * 商品操作日志 Mapper（DAO 层）
 *
 * <p>商家入库/修改/库存/上下架等操作全量留痕，支持分页追溯查询。</p>
 *
 * @author book-market
 */
@Mapper
public interface GoodsOperateLogMapper {

    /**
     * 新增操作日志
     *
     * @param log 日志实体
     * @return 影响行数
     */
    @Insert("INSERT INTO goods_operate_log(operator_id, operator_name, goods_id, goods_name, action, detail) " +
            "VALUES(#{operatorId}, #{operatorName}, #{goodsId}, #{goodsName}, #{action}, #{detail})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(GoodsOperateLog log);

    /**
     * 分页查询操作日志（可按商品ID过滤，时间倒序）
     *
     * @param goodsId 商品ID（可为 null 表示查全部）
     * @param offset  偏移量
     * @param limit   每页大小
     * @return 日志列表
     */
    @Select("<script>SELECT * FROM goods_operate_log " +
            "<if test='goodsId != null'>WHERE goods_id = #{goodsId}</if> " +
            "ORDER BY create_time DESC LIMIT #{offset}, #{limit}</script>")
    List<GoodsOperateLog> selectPage(@Param("goodsId") Long goodsId,
                                     @Param("offset") int offset,
                                     @Param("limit") int limit);

    /**
     * 统计日志总条数（分页用）
     *
     * @param goodsId 商品ID（可为 null）
     * @return 总条数
     */
    @Select("<script>SELECT COUNT(*) FROM goods_operate_log " +
            "<if test='goodsId != null'>WHERE goods_id = #{goodsId}</if></script>")
    long count(@Param("goodsId") Long goodsId);

    /**
     * 查询指定商品的全部操作日志（商品维度追溯）
     *
     * @param goodsId 商品ID
     * @return 日志列表
     */
    @Select("SELECT * FROM goods_operate_log WHERE goods_id = #{goodsId} ORDER BY create_time DESC")
    List<GoodsOperateLog> selectByGoodsId(@Param("goodsId") Long goodsId);
}
