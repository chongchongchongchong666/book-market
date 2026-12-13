package com.bookmarket.mapper;

import com.bookmarket.entity.UserFavorite;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 商品收藏夹 Mapper（DAO 层）
 *
 * @author book-market
 */
@Mapper
public interface UserFavoriteMapper {

    /**
     * 新增收藏
     *
     * @param favorite 收藏实体
     * @return 影响行数
     */
    @Insert("INSERT INTO user_favorite(user_id, goods_id) VALUES(#{userId}, #{goodsId})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(UserFavorite favorite);

    /**
     * 取消收藏（仅本人）
     *
     * @param userId  用户ID
     * @param goodsId 商品ID
     * @return 影响行数
     */
    @Delete("DELETE FROM user_favorite WHERE user_id = #{userId} AND goods_id = #{goodsId}")
    int deleteByUserAndGoods(@Param("userId") Long userId, @Param("goodsId") Long goodsId);

    /**
     * 按商品ID删除收藏（商品逻辑删除后清理收藏，避免死链）
     *
     * @param goodsId 商品ID
     * @return 影响行数
     */
    @Delete("DELETE FROM user_favorite WHERE goods_id = #{goodsId}")
    int deleteByGoodsId(@Param("goodsId") Long goodsId);

    /**
     * 查询用户对某商品的收藏记录（详情页收藏状态判断）
     *
     * @param userId  用户ID
     * @param goodsId 商品ID
     * @return 收藏记录（不存在返回 null）
     */
    @Select("SELECT * FROM user_favorite WHERE user_id = #{userId} AND goods_id = #{goodsId}")
    UserFavorite selectByUserAndGoods(@Param("userId") Long userId, @Param("goodsId") Long goodsId);

    /**
     * 分页查询用户收藏（按收藏时间倒序）
     *
     * @param userId 用户ID
     * @param offset 偏移量
     * @param limit  每页条数
     * @return 收藏列表
     */
    @Select("SELECT * FROM user_favorite WHERE user_id = #{userId} ORDER BY create_time DESC, id DESC " +
            "LIMIT #{offset}, #{limit}")
    List<UserFavorite> selectPageByUser(@Param("userId") Long userId,
                                        @Param("offset") int offset, @Param("limit") int limit);

    /**
     * 统计用户收藏总数（收藏夹分页与个人中心概览）
     *
     * @param userId 用户ID
     * @return 收藏总数
     */
    @Select("SELECT COUNT(*) FROM user_favorite WHERE user_id = #{userId}")
    long countByUser(@Param("userId") Long userId);
}
