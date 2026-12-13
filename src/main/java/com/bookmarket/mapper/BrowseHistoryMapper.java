package com.bookmarket.mapper;

import com.bookmarket.entity.BrowseHistory;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 浏览历史 Mapper（DAO 层）
 *
 * @author book-market
 */
@Mapper
public interface BrowseHistoryMapper {

    /**
     * 新增浏览记录
     *
     * @param history 浏览记录实体
     * @return 影响行数
     */
    @Insert("INSERT INTO browse_history(user_id, goods_id) VALUES(#{userId}, #{goodsId})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(BrowseHistory history);

    /**
     * 刷新最近浏览时间（重复浏览走此路径，不新增行）
     *
     * @param userId  用户ID
     * @param goodsId 商品ID
     * @return 影响行数
     */
    @Update("UPDATE browse_history SET browse_time = CURRENT_TIMESTAMP " +
            "WHERE user_id = #{userId} AND goods_id = #{goodsId}")
    int touch(@Param("userId") Long userId, @Param("goodsId") Long goodsId);

    /**
     * 删除浏览记录（仅本人）
     *
     * @param userId  用户ID
     * @param goodsId 商品ID
     * @return 影响行数
     */
    @Delete("DELETE FROM browse_history WHERE user_id = #{userId} AND goods_id = #{goodsId}")
    int deleteByUserAndGoods(@Param("userId") Long userId, @Param("goodsId") Long goodsId);

    /**
     * 清空用户浏览历史
     *
     * @param userId 用户ID
     * @return 影响行数
     */
    @Delete("DELETE FROM browse_history WHERE user_id = #{userId}")
    int clearByUser(@Param("userId") Long userId);

    /**
     * 按商品ID删除浏览记录（商品逻辑删除后清理，避免死链）
     *
     * @param goodsId 商品ID
     * @return 影响行数
     */
    @Delete("DELETE FROM browse_history WHERE goods_id = #{goodsId}")
    int deleteByGoodsId(@Param("goodsId") Long goodsId);

    /**
     * 分页查询用户浏览历史（按最近浏览时间倒序）
     *
     * @param userId 用户ID
     * @param offset 偏移量
     * @param limit  每页条数
     * @return 浏览记录列表
     */
    @Select("SELECT * FROM browse_history WHERE user_id = #{userId} ORDER BY browse_time DESC, id DESC " +
            "LIMIT #{offset}, #{limit}")
    List<BrowseHistory> selectPageByUser(@Param("userId") Long userId,
                                         @Param("offset") int offset, @Param("limit") int limit);

    /**
     * 统计用户浏览记录总数
     *
     * @param userId 用户ID
     * @return 记录总数
     */
    @Select("SELECT COUNT(*) FROM browse_history WHERE user_id = #{userId}")
    long countByUser(@Param("userId") Long userId);

    /**
     * 裁剪浏览历史：仅保留最近 keep 条（防无限增长）
     *
     * @param userId 用户ID
     * @param keep   保留条数
     * @return 影响行数
     */
    @Delete("DELETE FROM browse_history WHERE user_id = #{userId} AND id NOT IN " +
            "(SELECT id FROM (SELECT id FROM browse_history WHERE user_id = #{userId} " +
            "ORDER BY browse_time DESC, id DESC LIMIT #{keep}) t)")
    int trim(@Param("userId") Long userId, @Param("keep") int keep);
}
