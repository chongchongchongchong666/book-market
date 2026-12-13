package com.bookmarket.mapper;

import com.bookmarket.entity.User;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 用户 Mapper（DAO 层）
 *
 * <p>采用 MyBatis 注解方式映射 SQL，负责 sys_user 表的读写。</p>
 *
 * @author book-market
 */
@Mapper
public interface UserMapper {

    /**
     * 按登录账号查询用户
     *
     * @param username 登录账号
     * @return 用户实体（不存在返回 null）
     */
    @Select("SELECT * FROM sys_user WHERE username = #{username}")
    User selectByUsername(@Param("username") String username);

    /**
     * 按用户ID查询用户
     *
     * @param id 用户ID
     * @return 用户实体
     */
    @Select("SELECT * FROM sys_user WHERE id = #{id}")
    User selectById(@Param("id") Long id);

    /**
     * 新增用户（注册）
     *
     * @param user 用户实体
     * @return 影响行数
     */
    @Insert("INSERT INTO sys_user(username, password, nickname, role, status) " +
            "VALUES(#{username}, #{password}, #{nickname}, #{role}, #{status})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(User user);

    /**
     * 更新个人资料（昵称/邮箱/手机，个人中心）
     *
     * @param id       用户ID
     * @param nickname 昵称
     * @param email    邮箱（可空）
     * @param phone    手机号（可空）
     * @return 影响行数
     */
    @Update("UPDATE sys_user SET nickname = #{nickname}, email = #{email}, phone = #{phone} WHERE id = #{id}")
    int updateProfile(@Param("id") Long id, @Param("nickname") String nickname,
                      @Param("email") String email, @Param("phone") String phone);

    /**
     * 修改密码（BCrypt 哈希值写入，禁止明文）
     *
     * @param id       用户ID
     * @param password BCrypt 加密后的新密码
     * @return 影响行数
     */
    @Update("UPDATE sys_user SET password = #{password} WHERE id = #{id}")
    int updatePassword(@Param("id") Long id, @Param("password") String password);

    /**
     * 查询全部管理员账号（ADMIN/MERCHANT/FINANCE 三类管理角色）
     *
     * <p>用途：意见反馈提交后给三类管理员同时发送站内消息，保证反馈被真实接收。</p>
     *
     * @return 管理员用户列表
     */
    @Select("SELECT * FROM sys_user WHERE role IN ('ADMIN', 'MERCHANT', 'FINANCE') AND status = 1")
    java.util.List<User> selectAdmins();
}
