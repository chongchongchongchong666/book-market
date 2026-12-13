package com.bookmarket.mapper;

import com.bookmarket.entity.CartItem;
import org.apache.ibatis.annotations.*;

import java.util.List;

/**
 * 购物车 Mapper（DAO 层）
 *
 * <p>负责 cart_item 表读写。核心特性：
 * (user_id, goods_id) 唯一约束保证不重复加购；全部查询按 user_id 过滤实现用户数据隔离。</p>
 *
 * @author book-market
 */
@Mapper
public interface CartItemMapper {

    /**
     * 新增购物车记录
     *
     * @param cartItem 购物车项
     * @return 影响行数
     */
    @Insert("INSERT INTO cart_item(user_id, goods_id, count, checked) VALUES(#{userId}, #{goodsId}, #{count}, #{checked})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(CartItem cartItem);

    /**
     * 查询某用户购物车中指定商品的记录（判断重复加购）
     *
     * @param userId  用户ID
     * @param goodsId 商品ID
     * @return 购物车记录
     */
    @Select("SELECT * FROM cart_item WHERE user_id = #{userId} AND goods_id = #{goodsId}")
    CartItem selectByUserIdAndGoodsId(@Param("userId") Long userId, @Param("goodsId") Long goodsId);

    /**
     * 查询用户的全部购物车记录（按加入时间倒序，用户数据隔离）
     *
     * @param userId 用户ID
     * @return 购物车列表
     */
    @Select("SELECT * FROM cart_item WHERE user_id = #{userId} ORDER BY create_time DESC")
    List<CartItem> selectByUserId(@Param("userId") Long userId);

    /**
     * 按购物车记录ID查询（校验归属用户）
     *
     * @param id 购物车记录ID
     * @return 购物车记录
     */
    @Select("SELECT * FROM cart_item WHERE id = #{id}")
    CartItem selectById(@Param("id") Long id);

    /**
     * 按购物车记录ID批量查询并加行锁（下单结算用）
     *
     * <p>FOR UPDATE 在同一事务内锁定待结算记录：并发重复提交（连点/重试）时
     * 后一请求阻塞至前一事务提交，随后查不到记录即幂等失败，不会重复下单。</p>
     *
     * @param ids 购物车记录ID列表
     * @return 购物车记录列表
     */
    @Select("<script>SELECT * FROM cart_item WHERE id IN " +
            "<foreach collection='ids' item='cid' open='(' separator=',' close=')'>#{cid}</foreach>" +
            " FOR UPDATE</script>")
    List<CartItem> selectByIdsForUpdate(@Param("ids") List<Long> ids);

    /**
     * 修改购买数量
     *
     * @param id    购物车记录ID
     * @param count 新数量
     * @return 影响行数
     */
    @Update("UPDATE cart_item SET count = #{count} WHERE id = #{id}")
    int updateCount(@Param("id") Long id, @Param("count") Integer count);

    /**
     * 更新勾选状态（批量结算勾选）
     *
     * @param id      购物车记录ID
     * @param checked 1选中 0未选中
     * @return 影响行数
     */
    @Update("UPDATE cart_item SET checked = #{checked} WHERE id = #{id}")
    int updateChecked(@Param("id") Long id, @Param("checked") Integer checked);

    /**
     * 批量更新勾选状态（全选/取消全选，一次往返完成）
     *
     * <p>WHERE 条件带 user_id：即使传入他人购物车记录 ID 也不会被更新，
     * 归属隔离由 SQL 保证，无需逐条校验。</p>
     *
     * @param userId  用户ID（归属隔离）
     * @param ids     购物车记录ID列表
     * @param checked 1选中 0未选中
     * @return 影响行数
     */
    @Update("<script>UPDATE cart_item SET checked = #{checked} WHERE user_id = #{userId} AND id IN " +
            "<foreach collection='ids' item='cid' open='(' separator=',' close=')'>#{cid}</foreach>" +
            "</script>")
    int updateCheckedBatch(@Param("userId") Long userId, @Param("ids") List<Long> ids,
                           @Param("checked") Integer checked);

    /**
     * 删除单条购物车记录
     *
     * @param id 购物车记录ID
     * @return 影响行数
     */
    @Delete("DELETE FROM cart_item WHERE id = #{id}")
    int deleteById(@Param("id") Long id);

    /**
     * 批量删除购物车记录（结算成功后清理已购项）
     * 使用注解内嵌 script 实现 foreach 动态 SQL
     *
     * @param ids 购物车记录ID列表
     * @return 影响行数
     */
    @Delete("<script>DELETE FROM cart_item WHERE id IN " +
            "<foreach collection='ids' item='cid' open='(' separator=',' close=')'>#{cid}</foreach>" +
            "</script>")
    int deleteByIds(@Param("ids") List<Long> ids);

    /**
     * 统计用户购物车记录数（购物车角标展示）
     *
     * @param userId 用户ID
     * @return 记录数
     */
    @Select("SELECT COUNT(*) FROM cart_item WHERE user_id = #{userId}")
    long countByUserId(@Param("userId") Long userId);
}
