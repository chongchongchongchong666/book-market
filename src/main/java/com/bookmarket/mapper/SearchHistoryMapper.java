package com.bookmarket.mapper;

import com.bookmarket.entity.SearchHistory;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 搜索历史 Mapper（DAO 层）
 *
 * @author book-market
 */
@Mapper
public interface SearchHistoryMapper {

    /**
     * 新增搜索记录
     *
     * @param history 搜索记录实体
     * @return 影响行数
     */
    @Insert("INSERT INTO search_history(user_id, keyword) VALUES(#{userId}, #{keyword})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(SearchHistory history);

    /**
     * 刷新最近搜索时间（重复关键词走此路径，不新增行）
     *
     * @param userId  用户ID
     * @param keyword 关键词
     * @return 影响行数
     */
    @Update("UPDATE search_history SET search_time = CURRENT_TIMESTAMP " +
            "WHERE user_id = #{userId} AND keyword = #{keyword}")
    int touch(@Param("userId") Long userId, @Param("keyword") String keyword);

    /**
     * 查询用户全部搜索记录（调用方自行取前 N 条）
     *
     * @param userId 用户ID
     * @return 搜索记录列表（按时间倒序）
     */
    @Select("SELECT * FROM search_history WHERE user_id = #{userId} ORDER BY search_time DESC, id DESC")
    List<SearchHistory> selectByUserId(@Param("userId") Long userId);

    /**
     * 删除单条搜索记录（仅本人）
     *
     * @param userId  用户ID
     * @param keyword 关键词
     * @return 影响行数
     */
    @Delete("DELETE FROM search_history WHERE user_id = #{userId} AND keyword = #{keyword}")
    int deleteByUserAndKeyword(@Param("userId") Long userId, @Param("keyword") String keyword);

    /**
     * 清空用户搜索历史
     *
     * @param userId 用户ID
     * @return 影响行数
     */
    @Delete("DELETE FROM search_history WHERE user_id = #{userId}")
    int clearByUser(@Param("userId") Long userId);
}
