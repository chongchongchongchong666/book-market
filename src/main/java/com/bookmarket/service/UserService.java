package com.bookmarket.service;

import com.bookmarket.dto.RegisterForm;
import com.bookmarket.entity.User;

/**
 * 用户业务层接口
 *
 * <p>定义注册、登录等用户核心业务方法，实现类中完成密码加密、
 * 账号查重、状态校验等业务规则。</p>
 *
 * @author book-market
 */
public interface UserService {

    /**
     * 用户注册
     *
     * <p>业务规则：账号查重；密码 BCrypt 加密后存储（禁止明文落库）；默认角色普通用户。</p>
     *
     * @param form 注册表单
     * @return 注册成功的用户（不含密码）
     */
    User register(RegisterForm form);

    /**
     * 用户登录
     *
     * <p>业务规则：账号存在性校验；BCrypt 密码比对；账号状态校验。</p>
     *
     * @param username 登录账号
     * @param password 明文密码
     * @return 登录成功的用户信息
     */
    User login(String username, String password);

    /**
     * 按ID查询用户
     *
     * @param id 用户ID
     * @return 用户信息
     */
    User getById(Long id);

    /**
     * 更新个人资料（昵称/邮箱/手机，个人中心）
     *
     * <p>业务规则：昵称 2~30 字必填；邮箱/手机选填但格式校验；
     * 仅可修改本人资料，返回更新后的用户信息（不含密码）。</p>
     *
     * @param userId   用户ID
     * @param nickname 昵称
     * @param email    邮箱（可空）
     * @param phone    手机号（可空）
     * @return 更新后的用户
     */
    User updateProfile(Long userId, String nickname, String email, String phone);

    /**
     * 修改密码（个人中心）
     *
     * <p>业务规则：旧密码 BCrypt 比对正确方可修改；新密码 6~20 位并 BCrypt 加密落库。</p>
     *
     * @param userId      用户ID
     * @param oldPassword 旧密码（明文，仅比对不落库）
     * @param newPassword 新密码（明文，加密后落库）
     */
    void changePassword(Long userId, String oldPassword, String newPassword);

    /**
     * 个人中心数据概览（订单数/收藏数/未读消息数/地址数）
     *
     * @param userId 用户ID
     * @return 概览数据
     */
    com.bookmarket.vo.UserOverviewVO overview(Long userId);
}
