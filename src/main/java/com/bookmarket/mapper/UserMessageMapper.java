package com.bookmarket.mapper;

import com.bookmarket.entity.UserMessage;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 站内消息 Mapper（DAO 层）
 *
 * @author book-market
 */
@Mapper
public interface UserMessageMapper {

    /**
     * 新增站内消息
     *
     * @param message 消息实体
     * @return 影响行数
     */
    @Insert("INSERT INTO user_message(user_id, title, content, type, relate_id) " +
            "VALUES(#{userId}, #{title}, #{content}, #{type}, #{relateId})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(UserMessage message);

    /**
     * 按消息ID查询（标记已读前的归属校验）
     *
     * @param id 消息ID
     * @return 消息（不存在返回 null）
     */
    @Select("SELECT * FROM user_message WHERE id = #{id}")
    UserMessage selectById(@Param("id") Long id);

    /**
     * 分页查询用户消息（可选仅看未读，按发送时间倒序）
     *
     * @param userId     用户ID
     * @param unreadOnly true 仅查未读
     * @param offset     偏移量
     * @param limit      每页条数
     * @return 消息列表
     */
    @Select("<script>SELECT * FROM user_message WHERE user_id = #{userId} " +
            "<if test='unreadOnly'>AND is_read = 0</if> " +
            "ORDER BY create_time DESC, id DESC LIMIT #{offset}, #{limit}</script>")
    List<UserMessage> selectPageByUser(@Param("userId") Long userId, @Param("unreadOnly") boolean unreadOnly,
                                       @Param("offset") int offset, @Param("limit") int limit);

    /**
     * 统计用户消息总数（可选仅统计未读）
     *
     * @param userId     用户ID
     * @param unreadOnly true 仅统计未读
     * @return 消息总数
     */
    @Select("<script>SELECT COUNT(*) FROM user_message WHERE user_id = #{userId} " +
            "<if test='unreadOnly'>AND is_read = 0</if></script>")
    long countByUser(@Param("userId") Long userId, @Param("unreadOnly") boolean unreadOnly);

    /**
     * 统计用户未读消息数（导航栏角标）
     *
     * @param userId 用户ID
     * @return 未读消息数
     */
    @Select("SELECT COUNT(*) FROM user_message WHERE user_id = #{userId} AND is_read = 0")
    long countUnread(@Param("userId") Long userId);

    /**
     * 标记单条消息已读（仅本人）
     *
     * @param id     消息ID
     * @param userId 归属用户ID
     * @return 影响行数
     */
    @Update("UPDATE user_message SET is_read = 1 WHERE id = #{id} AND user_id = #{userId}")
    int markRead(@Param("id") Long id, @Param("userId") Long userId);

    /**
     * 全部标记已读
     *
     * @param userId 用户ID
     * @return 影响行数
     */
    @Update("UPDATE user_message SET is_read = 1 WHERE user_id = #{userId} AND is_read = 0")
    int markAllRead(@Param("userId") Long userId);
}
