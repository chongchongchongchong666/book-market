package com.bookmarket.exception;

import com.bookmarket.util.Result;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.net.URI;
import java.util.stream.Collectors;

/**
 * 全局异常处理器
 *
 * <p>基于 {@code @RestControllerAdvice} 统一拦截 Controller 层抛出的所有异常，
 * 转换为 {@link Result} 格式的友好错误响应，保证「所有接口请求与参数传递
 * 均包含完整的异常捕获与错误提示」。</p>
 *
 * <p>响应分流：JSON 接口请求返回统一 Result；浏览器页面请求（Accept 含 text/html）
 * 302 跳转到友好错误页 {@code /error-page}，不再把 JSON 直接甩给用户。</p>
 *
 * @author book-market
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** 页面型请求的友好错误页路径（由 HomeController#errorPage 渲染 error.html） */
    private static final String ERROR_PAGE_PATH = "/error-page";

    /**
     * 处理业务异常（BizException）
     *
     * @param e       业务异常
     * @param request 请求对象（用于分流页面/接口响应）
     * @return 统一错误响应（携带业务错误码与提示）
     */
    @ExceptionHandler(BizException.class)
    public ResponseEntity<?> handleBiz(BizException e, HttpServletRequest request) {
        log.warn("业务异常：code={}, message={}", e.getCode(), e.getMessage());
        return respond(request, e.getCode(), e.getMessage());
    }

    /**
     * 处理 @Valid 参数校验异常（MethodArgumentNotValidException）
     * 提取第一个字段错误作为提示，帮助用户快速定位问题
     *
     * @param e       参数校验异常
     * @param request 请求对象
     * @return 统一错误响应（400 + 字段错误提示）
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<?> handleValid(MethodArgumentNotValidException e, HttpServletRequest request) {
        String msg = e.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining("；"));
        log.warn("参数校验失败：{}", msg);
        return respond(request, 400, msg);
    }

    /**
     * 处理表单绑定异常（BindException，用于非 @RequestBody 的表单校验）
     *
     * @param e       绑定异常
     * @param request 请求对象
     * @return 统一错误响应（400 + 字段错误提示）
     */
    @ExceptionHandler(BindException.class)
    public ResponseEntity<?> handleBind(BindException e, HttpServletRequest request) {
        String msg = e.getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining("；"));
        log.warn("表单绑定失败：{}", msg);
        return respond(request, 400, msg);
    }

    /**
     * 处理请求体不可读异常（JSON 格式错误 / 请求体为空）
     * 属于客户端参数问题，返回 400 而非兜底 500，避免误导前端重试
     *
     * @param e       请求体解析异常
     * @param request 请求对象
     * @return 统一错误响应（400）
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<?> handleNotReadable(HttpMessageNotReadableException e, HttpServletRequest request) {
        log.warn("请求体解析失败：{}", e.getMessage());
        return respond(request, 400, "请求数据格式错误，请检查后重试");
    }

    /**
     * 处理缺少必填请求参数异常
     *
     * @param e       参数缺失异常
     * @param request 请求对象
     * @return 统一错误响应（400 + 缺失参数名）
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<?> handleMissingParam(MissingServletRequestParameterException e, HttpServletRequest request) {
        log.warn("缺少请求参数：{}", e.getParameterName());
        return respond(request, 400, "缺少必填参数：" + e.getParameterName());
    }

    /**
     * 处理请求参数类型不匹配（如 orderId=abc）
     *
     * @param e       类型不匹配异常
     * @param request 请求对象
     * @return 统一错误响应（400）
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<?> handleTypeMismatch(MethodArgumentTypeMismatchException e, HttpServletRequest request) {
        log.warn("参数类型不匹配：name={}, value={}", e.getName(), e.getValue());
        return respond(request, 400, "参数格式错误：" + e.getName());
    }

    /**
     * 处理数值转换异常（业务代码中的 Long.valueOf 等解析失败）
     *
     * @param e       数值转换异常
     * @param request 请求对象
     * @return 统一错误响应（400）
     */
    @ExceptionHandler(NumberFormatException.class)
    public ResponseEntity<?> handleNumberFormat(NumberFormatException e, HttpServletRequest request) {
        log.warn("数值解析失败：{}", e.getMessage());
        return respond(request, 400, "参数格式错误，请检查后重试");
    }

    /**
     * 处理请求方法不支持（如对页面路由发起 POST）
     *
     * @param e       方法不支持异常
     * @param request 请求对象
     * @return 统一错误响应（405）
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<?> handleMethodNotSupported(HttpRequestMethodNotSupportedException e,
                                                     HttpServletRequest request) {
        log.warn("请求方法不支持：method={}, uri={}", e.getMethod(), request.getRequestURI());
        return respond(request, 405, "不支持的请求方式");
    }

    /**
     * 处理静态资源不存在（Spring Boot 3 的 404 异常）
     *
     * <p>修复「404 被兜底处理器变成 500 系统繁忙」的问题。</p>
     *
     * @param e       资源不存在异常
     * @param request 请求对象
     * @return 统一错误响应（404）
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<?> handleNoResource(NoResourceFoundException e, HttpServletRequest request) {
        log.warn("资源不存在：uri={}", request.getRequestURI());
        return respond(request, 404, "请求的页面或资源不存在");
    }

    /**
     * 处理唯一约束冲突（如订单号/支付单号撞唯一索引）
     *
     * @param e       唯一约束冲突异常
     * @param request 请求对象
     * @return 统一错误响应（409）
     */
    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<?> handleDuplicateKey(DuplicateKeyException e, HttpServletRequest request) {
        log.warn("唯一约束冲突：{}", e.getMessage());
        return respond(request, 409, "数据重复提交，请刷新后重试");
    }

    /**
     * 处理文件上传超限异常
     *
     * @param e       上传超限异常
     * @param request 请求对象
     * @return 统一错误响应
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<?> handleUpload(MaxUploadSizeExceededException e, HttpServletRequest request) {
        return respond(request, 400, "上传文件过大，单个文件不能超过 5MB");
    }

    /**
     * 兜底处理：其他未预期异常（防止系统内部信息泄露给用户）
     *
     * @param e       任意异常
     * @param request 请求对象
     * @return 统一错误响应（500 通用提示）
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<?> handleOther(Exception e, HttpServletRequest request) {
        log.error("系统异常：", e);
        return respond(request, 500, "系统繁忙，请稍后重试");
    }

    /* ==================== 私有辅助方法 ==================== */

    /**
     * 按请求类型分流响应：接口请求返回统一 Result，页面请求跳转友好错误页
     *
     * @param request 请求对象
     * @param code    业务错误码
     * @param message 错误提示
     * @return JSON 错误响应或错误页重定向
     */
    private ResponseEntity<?> respond(HttpServletRequest request, int code, String message) {
        if (isPageRequest(request)) {
            // 浏览器页面导航：跳转友好错误页（避免用户看到裸 JSON）
            return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(ERROR_PAGE_PATH)).build();
        }
        // JSON 接口：保持 HTTP 200 + 业务码（前端统一按 code 分支处理）
        return ResponseEntity.ok(Result.error(code, message));
    }

    /**
     * 判断是否为浏览器页面导航请求（而非 JSON 接口 / Ajax 请求）
     *
     * @param request 请求对象
     * @return true 页面请求
     */
    private boolean isPageRequest(HttpServletRequest request) {
        if ("XMLHttpRequest".equals(request.getHeader("X-Requested-With"))) {
            return false;
        }
        String uri = request.getRequestURI();
        if (uri != null && (uri.startsWith("/api/") || uri.contains("/api/"))) {
            return false;
        }
        String accept = request.getHeader("Accept");
        return accept != null && accept.contains("text/html");
    }
}
