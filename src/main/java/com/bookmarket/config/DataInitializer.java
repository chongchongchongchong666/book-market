package com.bookmarket.config;

import com.bookmarket.entity.User;
import com.bookmarket.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 演示数据初始化器
 *
 * <p>应用首次启动（sys_user 表为空）时自动创建三类演示账号，
 * 密码统一为 123456，使用 BCrypt 加密存储（保证「密码非明文存储」）：</p>
 * <ul>
 *   <li>admin    —— 管理员</li>
 *   <li>merchant —— 商家（对应 sql/init.sql 演示商品的 merchant_id=2）</li>
 *   <li>student  —— 普通用户（买家）</li>
 * </ul>
 *
 * @author book-market
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitializer implements ApplicationRunner {

    /** 用户 Mapper */
    private final UserMapper userMapper;

    /** BCrypt 密码加密器 */
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    /** 初始化开关（book.init-enabled，默认开启） */
    @Value("${book.init-enabled:true}")
    private boolean initEnabled;

    /**
     * 应用启动后执行初始化
     *
     * @param args 启动参数
     */
    @Override
    public void run(org.springframework.boot.ApplicationArguments args) {
        // 开关关闭时跳过初始化
        if (!initEnabled) {
            return;
        }
        // 逐账号增量创建（旧库已有账号自动跳过，新增角色可平滑补建）
        createIfAbsent("admin", "123456", "管理员", "ADMIN");
        createIfAbsent("merchant", "123456", "书屋商家", "MERCHANT");
        createIfAbsent("student", "123456", "爱读书的同学", "USER");
        createIfAbsent("finance", "123456", "流水管理员", "FINANCE");
        log.info("演示账号初始化完成：admin / merchant / student / finance（密码均为 123456）");
    }

    /**
     * 账号不存在时创建（增量补建，幂等）
     *
     * @param username    登录账号
     * @param rawPassword 明文密码
     * @param nickname    昵称
     * @param role        角色
     */
    private void createIfAbsent(String username, String rawPassword, String nickname, String role) {
        if (userMapper.selectByUsername(username) == null) {
            createUser(username, rawPassword, nickname, role);
        }
    }

    /**
     * 创建单个演示用户
     *
     * @param username 登录账号
     * @param rawPassword 明文密码（加密后存储）
     * @param nickname 昵称
     * @param role 角色
     */
    private void createUser(String username, String rawPassword, String nickname, String role) {
        User user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setNickname(nickname);
        user.setRole(role);
        user.setStatus(1);
        userMapper.insert(user);
    }
}
