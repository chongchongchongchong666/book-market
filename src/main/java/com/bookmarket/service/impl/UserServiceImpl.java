package com.bookmarket.service.impl;

import com.bookmarket.dto.RegisterForm;
import com.bookmarket.entity.User;
import com.bookmarket.exception.BizException;
import com.bookmarket.mapper.OrderInfoMapper;
import com.bookmarket.mapper.UserAddressMapper;
import com.bookmarket.mapper.UserFavoriteMapper;
import com.bookmarket.mapper.UserMapper;
import com.bookmarket.mapper.UserMessageMapper;
import com.bookmarket.service.UserService;
import com.bookmarket.vo.UserOverviewVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * 用户业务层实现类
 *
 * <p>关键实现点：密码一律使用 BCrypt 加密存储（满足「密码非明文存储」要求），
 * 登录时通过 BCrypt 比对验证。</p>
 *
 * @author book-market
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    /** 用户 Mapper（构造器注入） */
    private final UserMapper userMapper;

    /** 订单 Mapper（个人中心概览统计） */
    private final OrderInfoMapper orderInfoMapper;

    /** 收藏 Mapper（个人中心概览统计） */
    private final UserFavoriteMapper favoriteMapper;

    /** 地址 Mapper（个人中心概览统计） */
    private final UserAddressMapper addressMapper;

    /** 消息 Mapper（个人中心概览统计） */
    private final UserMessageMapper messageMapper;

    /** BCrypt 密码加密器（单向哈希 + 随机盐） */
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    /**
     * 用户注册
     *
     * @param form 注册表单
     * @return 注册成功的用户（密码置空，不外泄）
     */
    @Override
    public User register(RegisterForm form) {
        // 1. 账号查重：已存在则拒绝注册
        User exist = userMapper.selectByUsername(form.getUsername());
        if (exist != null) {
            throw new BizException(400, "账号已存在，请更换账号");
        }
        // 2. 组装用户实体，密码 BCrypt 加密（禁止明文落库）
        User user = new User();
        user.setUsername(form.getUsername());
        user.setPassword(passwordEncoder.encode(form.getPassword()));
        user.setNickname(form.getNickname());
        user.setRole("USER");   // 默认注册为普通用户
        user.setStatus(1);
        // 3. 持久化
        userMapper.insert(user);
        log.info("用户注册成功：username={}", user.getUsername());
        // 4. 返回前清空密码，避免敏感信息外泄
        user.setPassword(null);
        return user;
    }

    /**
     * 用户登录
     *
     * @param username 登录账号
     * @param password 明文密码
     * @return 登录成功的用户信息（密码置空）
     */
    @Override
    public User login(String username, String password) {
        // 1. 账号存在性校验
        User user = userMapper.selectByUsername(username);
        if (user == null) {
            throw new BizException(400, "账号不存在");
        }
        // 2. BCrypt 密码比对（数据库仅存哈希值）
        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new BizException(400, "密码错误");
        }
        // 3. 账号状态校验
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BizException(403, "账号已被禁用，请联系管理员");
        }
        log.info("用户登录成功：username={}, role={}", user.getUsername(), user.getRole());
        user.setPassword(null);
        return user;
    }

    /**
     * 按ID查询用户
     *
     * @param id 用户ID
     * @return 用户信息
     */
    @Override
    public User getById(Long id) {
        return userMapper.selectById(id);
    }

    /**
     * 更新个人资料（昵称/邮箱/手机）
     *
     * @param userId   用户ID
     * @param nickname 昵称
     * @param email    邮箱（可空）
     * @param phone    手机号（可空）
     * @return 更新后的用户（密码置空）
     */
    @Override
    public User updateProfile(Long userId, String nickname, String email, String phone) {
        // 1. 昵称校验：2~30 字必填
        String nick = nickname == null ? "" : nickname.trim();
        if (nick.length() < 2 || nick.length() > 30) {
            throw new BizException(400, "昵称须为 2~30 个字符");
        }
        // 2. 邮箱校验：选填，但填写时须为合法格式
        String mail = email == null || email.isBlank() ? null : email.trim();
        if (mail != null && !mail.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            throw new BizException(400, "邮箱格式不正确");
        }
        if (mail != null && mail.length() > 50) {
            throw new BizException(400, "邮箱不能超过 50 个字符");
        }
        // 3. 手机号校验：选填，但填写时须为 11 位数字
        String tel = phone == null || phone.isBlank() ? null : phone.trim();
        if (tel != null && !tel.matches("\\d{11}")) {
            throw new BizException(400, "手机号须为 11 位数字");
        }
        // 4. 持久化并返回最新信息（密码置空，不外泄）
        userMapper.updateProfile(userId, nick, mail, tel);
        User user = userMapper.selectById(userId);
        user.setPassword(null);
        log.info("个人资料已更新：userId={}", userId);
        return user;
    }

    /**
     * 修改密码（旧密码校验 + 新密码 BCrypt 加密落库）
     *
     * @param userId      用户ID
     * @param oldPassword 旧密码
     * @param newPassword 新密码
     */
    @Override
    public void changePassword(Long userId, String oldPassword, String newPassword) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(404, "用户不存在");
        }
        // 1. 旧密码 BCrypt 比对（防止越权改密）
        if (oldPassword == null || !passwordEncoder.matches(oldPassword, user.getPassword())) {
            throw new BizException(400, "原密码错误");
        }
        // 2. 新密码强度校验：6~20 位
        if (newPassword == null || newPassword.length() < 6 || newPassword.length() > 20) {
            throw new BizException(400, "新密码须为 6~20 个字符");
        }
        if (newPassword.equals(oldPassword)) {
            throw new BizException(400, "新密码不能与原密码相同");
        }
        // 3. 新密码 BCrypt 加密后落库（禁止明文）
        userMapper.updatePassword(userId, passwordEncoder.encode(newPassword));
        log.info("密码修改成功：userId={}", userId);
    }

    /**
     * 个人中心数据概览（订单数/收藏数/未读消息数/地址数）
     *
     * @param userId 用户ID
     * @return 概览数据
     */
    @Override
    public UserOverviewVO overview(Long userId) {
        UserOverviewVO vo = new UserOverviewVO();
        vo.setOrderCount(orderInfoMapper.countByUser(userId, null, null));
        vo.setFavoriteCount(favoriteMapper.countByUser(userId));
        vo.setUnreadMessageCount(messageMapper.countUnread(userId));
        vo.setAddressCount(addressMapper.countByUser(userId));
        return vo;
    }
}
