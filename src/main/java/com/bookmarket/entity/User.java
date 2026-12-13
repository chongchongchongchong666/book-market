package com.bookmarket.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户实体类（对应数据表 sys_user）
 *
 * <p>角色取值：USER=普通用户（买家）、MERCHANT=商家、ADMIN=管理员。
 * 密码字段仅存储 BCrypt 加密后的哈希值，禁止出现明文。</p>
 *
 * @author book-market
 */
@Data
public class User {

    /** 用户ID（主键自增） */
    private Long id;

    /** 登录账号（唯一） */
    private String username;

    /** 密码（BCrypt 加密存储，非明文） */
    private String password;

    /** 昵称 */
    private String nickname;

    /** 邮箱（个人资料，选填） */
    private String email;

    /** 手机号（个人资料，选填） */
    private String phone;

    /** 角色：USER普通用户 / MERCHANT商家 / ADMIN管理员 */
    private String role;

    /** 账号状态：1正常 0禁用 */
    private Integer status;

    /** 创建时间 */
    private LocalDateTime createTime;
}
