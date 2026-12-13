package com.bookmarket.mapper;

import com.bookmarket.entity.BookReview;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 书评 Mapper（DAO 层）
 *
 * @author book-market
 */
@Mapper
public interface BookReviewMapper {

    /**
     * 新增书评
     *
     * @param review 书评实体
     * @return 影响行数
     */
    @Insert("INSERT INTO book_review(goods_id, user_id, nickname, rating, content) " +
            "VALUES(#{goodsId}, #{userId}, #{nickname}, #{rating}, #{content})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(BookReview review);

    /**
     * 查询某用户对某商品的书评（防重复评价）
     *
     * @param goodsId 商品ID
     * @param userId  用户ID
     * @return 书评（不存在返回 null）
     */
    @Select("SELECT * FROM book_review WHERE goods_id = #{goodsId} AND user_id = #{userId}")
    BookReview selectByGoodsIdAndUserId(@Param("goodsId") Long goodsId, @Param("userId") Long userId);

    /**
     * 分页查询商品书评（按发布时间倒序）
     *
     * @param goodsId 商品ID
     * @param offset  偏移量
     * @param limit   每页大小
     * @return 书评列表
     */
    @Select("SELECT * FROM book_review WHERE goods_id = #{goodsId} " +
            "ORDER BY create_time DESC, id DESC LIMIT #{offset}, #{limit}")
    List<BookReview> selectPage(@Param("goodsId") Long goodsId,
                                @Param("offset") int offset,
                                @Param("limit") int limit);

    /**
     * 统计商品书评总数（分页与评分统计共用）
     *
     * @param goodsId 商品ID
     * @return 评价总数
     */
    @Select("SELECT COUNT(*) FROM book_review WHERE goods_id = #{goodsId}")
    long countByGoodsId(@Param("goodsId") Long goodsId);

    /**
     * 计算商品平均评分（数据库聚合，无评价返回 null）
     *
     * @param goodsId 商品ID
     * @return 平均评分
     */
    @Select("SELECT AVG(rating) FROM book_review WHERE goods_id = #{goodsId}")
    Double selectAvgRating(@Param("goodsId") Long goodsId);
}
