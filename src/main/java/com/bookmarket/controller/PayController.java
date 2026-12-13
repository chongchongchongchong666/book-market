package com.bookmarket.controller;

import com.bookmarket.entity.User;
import com.bookmarket.exception.BizException;
import com.bookmarket.interceptor.LoginInterceptor;
import com.bookmarket.service.OrderService;
import com.bookmarket.service.PayService;
import com.bookmarket.util.Result;
import com.bookmarket.vo.PayStatusVO;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;

/**
 * 模拟支付控制器（前后端分离 JSON 规范）
 *
 * <p>标准支付状态响应结构 {@link PayStatusVO}：
 * create（创建支付单）/ status（轮询查询）/ confirm（密码确认 + 回调处理）。</p>
 *
 * <p>安全约束：/pay 与 /api/pay/** 全部在拦截器登录保护范围内；
 * status/confirm/notify 均做订单归属校验，notify 额外要求回调签名，
 * 杜绝「凭 payNo 把他人订单改为已支付」的越权路径。</p>
 *
 * @author book-market
 */
@Controller
@RequiredArgsConstructor
public class PayController {

    /** 模拟支付业务层 */
    private final PayService payService;

    /** 订单业务层（收银台页面订单归属校验） */
    private final OrderService orderService;

    /** 回调签名密钥（模拟第三方通知验签，生产环境由环境变量注入） */
    @Value("${book.pay.notify-secret:bookmarket-demo-notify-secret}")
    private String notifySecret;

    /**
     * 收银台页面（微信支付风格）
     *
     * @param orderId 业务订单ID
     * @param model   视图模型
     * @param session 会话对象
     * @return 收银台视图名
     */
    @GetMapping("/pay")
    public String payPage(@RequestParam("orderId") Long orderId,
                          org.springframework.ui.Model model, HttpSession session) {
        // 归属校验：仅本人订单可进入收银台，越权按 404 处理
        orderService.detail(currentUser(session).getId(), orderId);
        model.addAttribute("orderId", orderId);
        return "pay";
    }

    /**
     * 创建支付单接口（进入收银台）
     *
     * @param params  参数（orderId）
     * @param session 会话对象
     * @return 支付状态
     */
    @PostMapping("/api/pay/create")
    @ResponseBody
    public Result<PayStatusVO> create(@RequestBody Map<String, Long> params, HttpSession session) {
        Long orderId = params.get("orderId");
        if (orderId == null) {
            throw new BizException(400, "订单ID不能为空");
        }
        return Result.success(payService.createPayOrder(orderId, currentUser(session)));
    }

    /**
     * 支付状态查询接口（前端轮询）
     *
     * @param payNo   支付单号
     * @param session 会话对象
     * @return 支付状态
     */
    @GetMapping("/api/pay/status")
    @ResponseBody
    public Result<PayStatusVO> status(@RequestParam("payNo") String payNo, HttpSession session) {
        return Result.success(payService.queryStatus(payNo, currentUser(session)));
    }

    /**
     * 支付确认接口（6 位支付密码 -> 模拟支付 -> 回调处理）
     *
     * @param params  参数（payNo/payPassword/payType）
     * @param session 会话对象
     * @return 支付状态
     */
    @PostMapping("/api/pay/confirm")
    @ResponseBody
    public Result<PayStatusVO> confirm(@RequestBody Map<String, String> params, HttpSession session) {
        String payNo = params.get("payNo");
        String payPassword = params.get("payPassword");
        String payType = params.getOrDefault("payType", "WECHAT");
        if (payNo == null || payNo.isBlank()) {
            throw new BizException(400, "支付单号不能为空");
        }
        return Result.success(payService.confirmPay(payNo, payPassword, payType, currentUser(session)));
    }

    /**
     * 模拟支付结果回调接口（模拟第三方异步通知，可重复调用验证幂等）
     *
     * <p>双重校验：① 回调签名（HMAC-SHA256，模拟第三方渠道签名）；② 订单归属。</p>
     *
     * @param payNo     支付单号
     * @param signature 回调签名（请求头 X-Pay-Signature）
     * @param session   会话对象
     * @return 支付状态
     */
    @PostMapping("/api/pay/notify")
    @ResponseBody
    public Result<PayStatusVO> notify(@RequestParam("payNo") String payNo,
                                      @RequestParam(value = "payType", required = false) String payType,
                                      @RequestHeader(value = "X-Pay-Signature", required = false) String signature,
                                      HttpSession session) {
        // 1. 回调验签：签名缺失或不匹配一律拒绝（防伪造支付成功通知）
        if (!verifySignature(payNo, signature)) {
            throw new BizException(403, "回调签名校验失败");
        }
        // 2. 归属校验 + 幂等处理（Service 层）；payType 缺省时保留支付单原值
        return Result.success(payService.handleNotify(payNo, payType, currentUser(session)));
    }

    /* ==================== 私有辅助方法 ==================== */

    /**
     * 校验回调签名：HMAC-SHA256(密钥, payNo) 的十六进制小写，定长比较防时序攻击
     *
     * @param payNo     支付单号
     * @param signature 请求头携带的签名
     * @return true 签名有效
     */
    private boolean verifySignature(String payNo, String signature) {
        if (signature == null || signature.isBlank() || payNo == null) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(notifySecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String expected = HexFormat.of().formatHex(mac.doFinal(payNo.getBytes(StandardCharsets.UTF_8)));
            return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                    signature.trim().toLowerCase().getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new BizException(403, "回调签名校验失败");
        }
    }

    /**
     * 从 Session 获取当前登录用户（未登录抛 401）
     *
     * @param session 会话对象
     * @return 当前用户
     */
    private User currentUser(HttpSession session) {
        User user = (User) session.getAttribute(LoginInterceptor.SESSION_USER_KEY);
        if (user == null) {
            throw new BizException(401, "请先登录后再支付");
        }
        return user;
    }
}
