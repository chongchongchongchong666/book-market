package com.bookmarket.mapper;

import com.bookmarket.entity.UserFeedback;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 意见反馈 Mapper（DAO 层，对应独立反馈表 user_feedback）
 *
 * <p>两类查询权限由 Service 层保证：用户侧仅查本人（selectByUserId），
 * 管理侧（ADMIN/MERCHANT/FINANCE）可查全部（selectPage / countAll）。</p>
 *
 * @author book-market
 */
@Mapper
public interface UserFeedbackMapper {

    /**
     * 提交意见反馈
     *
     * @param feedback 反馈实体
     * @return 影响行数
     */
    @Insert("INSERT INTO user_feedback(user_id, category, content, contact, status) " +
            "VALUES(#{userId}, #{category}, #{content}, #{contact}, #{status})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(UserFeedback feedback);

    /**
     * 查询用户的反馈记录（按提交时间倒序；普通用户仅能查本人）
     *
     * @param userId 用户ID
     * @return 反馈列表
     */
    @Select("SELECT * FROM user_feedback WHERE user_id = #{userId} ORDER BY create_time DESC, id DESC")
    List<UserFeedback> selectByUserId(@Param("userId") Long userId);

    /**
     * 统计用户反馈总数（个人中心概览）
     *
     * @param userId 用户ID
     * @return 反馈总数
     */
    @Select("SELECT COUNT(*) FROM user_feedback WHERE user_id = #{userId}")
    long countByUser(@Param("userId") Long userId);

    /**
     * 按ID查询单条反馈（回复前校验存在性）
     *
     * @param id 反馈ID
     * @return 反馈记录（可能为 null）
     */
    @Select("SELECT * FROM user_feedback WHERE id = #{id}")
    UserFeedback selectById(@Param("id") Long id);

    /**
     * 管理侧分页查询全部反馈（支持状态/分类/关键字筛选）
     *
     * @param status   状态筛选（可空：PENDING / REPLIED）
     * @param category 分类筛选（可空）
     * @param keyword  内容/联系方式关键字（可空）
     * @param offset   分页偏移
     * @param limit    每页条数
     * @return 反馈列表
     */
    @Select("<script>" +
            "SELECT * FROM user_feedback WHERE 1=1" +
            "<if test='status != null and status != \"\"'> AND status = #{status}</if>" +
            "<if test='category != null and category != \"\"'> AND category = #{category}</if>" +
            "<if test='keyword != null and keyword != \"\"'>" +
            " AND (content LIKE CONCAT('%', #{keyword}, '%') OR contact LIKE CONCAT('%', #{keyword}, '%'))" +
            "</if>" +
            " ORDER BY create_time DESC, id DESC LIMIT #{offset}, #{limit}" +
            "</script>")
    List<UserFeedback> selectPage(@Param("status") String status,
                                  @Param("category") String category,
                                  @Param("keyword") String keyword,
                                  @Param("offset") int offset,
                                  @Param("limit") int limit);

    /**
     * 管理侧统计反馈总数（与 selectPage 筛选条件一致）
     *
     * @param status   状态筛选（可空）
     * @param category 分类筛选（可空）
     * @param keyword  关键字（可空）
     * @return 满足条件的反馈总数
     */
    @Select("<script>" +
            "SELECT COUNT(*) FROM user_feedback WHERE 1=1" +
            "<if test='status != null and status != \"\"'> AND status = #{status}</if>" +
            "<if test='category != null and category != \"\"'> AND category = #{category}</if>" +
            "<if test='keyword != null and keyword != \"\"'>" +
            " AND (content LIKE CONCAT('%', #{keyword}, '%') OR contact LIKE CONCAT('%', #{keyword}, '%'))" +
            "</if>" +
            "</script>")
    long countAll(@Param("status") String status,
                  @Param("category") String category,
                  @Param("keyword") String keyword);

    /**
     * 统计待审批反馈数（管理端待办角标）
     *
     * @return 待审批反馈数
     */
    @Select("SELECT COUNT(*) FROM user_feedback WHERE status = 'PENDING'")
    long countPending();

    /**
     * 管理员审批反馈（条件更新防重复审批：仅待审批状态可流转）
     *
     * <p>状态机流转：PENDING → APPROVED / REJECTED（终态）。
     * WHERE 条件携带 status='PENDING'，并发重复审批时影响行数为 0，
     * 由 Service 层识别并抛出 409，保证审批恰好一次（exactly-once）。</p>
     *
     * @param id            反馈ID
     * @param status        目标状态（APPROVED / REJECTED）
     * @param reply         审批意见（通过意见 / 驳回理由）
     * @param replyUserId   审批的管理员ID
     * @param replyUserName 审批的管理员昵称
     * @return 影响行数（0 表示反馈已被审批过或不存在）
     */
    @Update("UPDATE user_feedback SET status = #{status}, reply = #{reply}, reply_user_id = #{replyUserId}, " +
            "reply_user_name = #{replyUserName}, reply_time = NOW() " +
            "WHERE id = #{id} AND status = 'PENDING'")
    int updateStatus(@Param("id") Long id,
                     @Param("status") String status,
                     @Param("reply") String reply,
                     @Param("replyUserId") Long replyUserId,
                     @Param("replyUserName") String replyUserName);
}
