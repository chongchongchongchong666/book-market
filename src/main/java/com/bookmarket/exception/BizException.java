package com.bookmarket.exception;

import lombok.Getter;

/**
 * 业务异常类
 *
 * <p>承载可预期的业务规则失败（如库存不足、参数不合法、重复加购等），
 * 由 {@link GlobalExceptionHandler} 统一捕获并转换为友好的错误提示。</p>
 *
 * @author book-market
 */
@Getter
public class BizException extends RuntimeException {

    /** 错误码（400参数错误 / 401未登录 / 403无权限 / 500业务失败） */
    private final int code;

    /**
     * 构造业务异常（默认 500 业务失败码）
     *
     * @param message 错误提示信息
     */
    public BizException(String message) {
        super(message);
        this.code = 500;
    }

    /**
     * 构造业务异常（指定错误码）
     *
     * @param code    错误码
     * @param message 错误提示信息
     */
    public BizException(int code, String message) {
        super(message);
        this.code = code;
    }
}
