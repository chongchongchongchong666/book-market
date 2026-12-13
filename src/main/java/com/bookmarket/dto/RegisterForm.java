package com.bookmarket.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 用户注册表单对象（DTO）
 *
 * @author book-market
 */
@Data
public class RegisterForm {

    /** 登录账号：4~20 位字母/数字/下划线 */
    @NotBlank(message = "账号不能为空")
    @Pattern(regexp = "^[a-zA-Z0-9_]{4,20}$", message = "账号须为 4~20 位字母、数字或下划线")
    private String username;

    /** 密码：6~20 位（存储时 BCrypt 加密，禁止明文落库） */
    @NotBlank(message = "密码不能为空")
    @Size(min = 6, max = 20, message = "密码长度须在 6~20 位之间")
    private String password;

    /** 昵称：2~15 字 */
    @NotBlank(message = "昵称不能为空")
    @Size(min = 2, max = 15, message = "昵称长度须在 2~15 个字符之间")
    private String nickname;
}
