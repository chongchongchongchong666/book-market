package com.bookmarket.util;

import lombok.Data;

/**
 * 统一响应结果封装类
 *
 * <p>所有接口统一返回 {code, message, data} 三段式结构，
 * 前端据此做统一的成功/失败提示与异常捕获。</p>
 *
 * @param <T> 业务数据类型
 * @author book-market
 */
@Data
public class Result<T> {

    /** 响应码：200成功，400参数错误，401未登录，403无权限，500业务异常 */
    private int code;

    /** 提示信息 */
    private String message;

    /** 业务数据 */
    private T data;

    /**
     * 私有构造（统一使用静态工厂方法创建）
     *
     * @param code    响应码
     * @param message 提示信息
     * @param data    业务数据
     */
    private Result(int code, String message, T data) {
        this.code = code;
        this.message = message;
        this.data = data;
    }

    /**
     * 成功响应（带数据）
     *
     * @param data 业务数据
     * @return 成功结果
     */
    public static <T> Result<T> success(T data) {
        return new Result<>(200, "操作成功", data);
    }

    /**
     * 成功响应（无数据，自定义提示）
     *
     * @param message 提示信息
     * @return 成功结果
     */
    public static <T> Result<T> success(String message) {
        return new Result<>(200, message, null);
    }

    /**
     * 成功响应（自定义提示 + 数据）
     *
     * @param message 提示信息
     * @param data    业务数据
     * @return 成功结果
     */
    public static <T> Result<T> success(String message, T data) {
        return new Result<>(200, message, data);
    }

    /**
     * 失败响应
     *
     * @param code    错误码
     * @param message 错误提示
     * @return 失败结果
     */
    public static <T> Result<T> error(int code, String message) {
        return new Result<>(code, message, null);
    }

    /**
     * 业务失败响应（默认 500）
     *
     * @param message 错误提示
     * @return 失败结果
     */
    public static <T> Result<T> error(String message) {
        return new Result<>(500, message, null);
    }
}
