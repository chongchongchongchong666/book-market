package com.bookmarket.service;

import com.bookmarket.entity.User;
import com.bookmarket.exception.BizException;
import com.bookmarket.mapper.UserMapper;
import com.bookmarket.vo.UserOverviewVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 个人中心用户资料测试（资料编辑 / 修改密码 / 数据概览）
 *
 * <p>覆盖场景：昵称/邮箱/手机更新与格式校验、旧密码校验改密、
 * 新密码强度与相同密码拦截、BCrypt 非明文存储验证、数据概览计数。</p>
 *
 * @author book-market
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("个人中心测试（资料/改密/概览）")
class UserProfileTest {

    @Autowired
    private UserService userService;

    @Autowired
    private UserMapper userMapper;

    /** 测试用户 */
    private User user;

    /**
     * 每个测试前准备：一个已知密码的用户
     */
    @BeforeEach
    void setUp() {
        user = createUser("profile_user");
    }

    /**
     * 资料更新：昵称/邮箱/手机持久化
     */
    @Test
    @DisplayName("资料：昵称/邮箱/手机更新成功")
    void testUpdateProfile() {
        User updated = userService.updateProfile(user.getId(), "书卷达人", "reader@test.com", "13800000001");

        assertEquals("书卷达人", updated.getNickname());
        assertEquals("reader@test.com", updated.getEmail());
        assertEquals("13800000001", updated.getPhone());
        assertNull(updated.getPassword(), "返回的用户信息不应携带密码");
    }

    /**
     * 资料校验：昵称过短/邮箱格式/手机号格式被拒绝
     */
    @Test
    @DisplayName("资料：字段格式校验")
    void testProfileValidate() {
        assertEquals(400, assertThrows(BizException.class,
                () -> userService.updateProfile(user.getId(), "a", null, null)).getCode(), "昵称过短应 400");
        assertEquals(400, assertThrows(BizException.class,
                () -> userService.updateProfile(user.getId(), "合法昵称", "not-an-email", null)).getCode(), "非法邮箱应 400");
        assertEquals(400, assertThrows(BizException.class,
                () -> userService.updateProfile(user.getId(), "合法昵称", null, "123")).getCode(), "非法手机号应 400");
    }

    /**
     * 修改密码：原密码校验 + 新密码生效（旧密码失效）
     */
    @Test
    @DisplayName("改密：原密码校验与新密码生效")
    void testChangePassword() {
        // 原密码错误应拒绝
        assertEquals(400, assertThrows(BizException.class,
                () -> userService.changePassword(user.getId(), "wrong-pass", "new-pass-123")).getCode(), "原密码错误应 400");

        // 正确原密码修改成功
        userService.changePassword(user.getId(), "old-pass-123", "new-pass-456");
        User logged = userService.login(user.getUsername(), "new-pass-456");
        assertEquals(user.getId(), logged.getId(), "新密码应可登录");
    }

    /**
     * 改密校验：新密码过短 / 与原密码相同被拒绝
     */
    @Test
    @DisplayName("改密：新密码强度与去重校验")
    void testChangePasswordValidate() {
        assertEquals(400, assertThrows(BizException.class,
                () -> userService.changePassword(user.getId(), "old-pass-123", "123")).getCode(), "新密码过短应 400");
        assertEquals(400, assertThrows(BizException.class,
                () -> userService.changePassword(user.getId(), "old-pass-123", "old-pass-123")).getCode(), "新旧密码相同应 400");
    }

    /**
     * 改密后密码非明文存储（BCrypt 哈希）
     */
    @Test
    @DisplayName("改密：密码 BCrypt 非明文存储")
    void testPasswordNotPlain() {
        userService.changePassword(user.getId(), "old-pass-123", "new-pass-456");
        User raw = userMapper.selectById(user.getId());
        assertNotEquals("new-pass-456", raw.getPassword(), "数据库不应存明文密码");
        assertTrue(raw.getPassword().startsWith("$2a$") || raw.getPassword().startsWith("$2b$"),
                "密码应为 BCrypt 哈希");
    }

    /**
     * 数据概览：订单/收藏/地址计数正确
     */
    @Test
    @DisplayName("概览：四项计数正确")
    void testOverview() {
        UserOverviewVO vo = userService.overview(user.getId());
        assertEquals(0, vo.getOrderCount());
        assertEquals(0, vo.getFavoriteCount());
        assertEquals(0, vo.getUnreadMessageCount());
        assertEquals(0, vo.getAddressCount());
    }

    /* ==================== 私有辅助方法 ==================== */

    /**
     * 创建已知密码的测试用户（走注册链路，密码 BCrypt 加密落库）
     */
    private User createUser(String prefix) {
        com.bookmarket.dto.RegisterForm form = new com.bookmarket.dto.RegisterForm();
        form.setUsername(prefix + "_" + java.util.UUID.randomUUID().toString().substring(0, 8));
        form.setPassword("old-pass-123");
        form.setNickname("资料测试用户");
        return userService.register(form);
    }
}
