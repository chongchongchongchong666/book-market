package com.bookmarket.service;

import com.bookmarket.entity.PayOrder;
import com.bookmarket.entity.User;
import com.bookmarket.vo.PayStatusVO;

/**
 * 模拟支付业务层接口
 *
 * <p>与微信支付交互高度近似的模拟支付全流程：
 * 创建支付单 → 支付确认（密码）→ 支付结果回调处理 → 订单状态更新。
 * 不对接真实第三方渠道，但保留「回调通知 + 幂等处理」的真实链路结构。</p>
 *
 * @author book-market
 */
public interface PayService {

    /**
     * 创建支付单（进入收银台）
     *
     * <p>业务规则：订单必须属于当前用户且状态为 SUBMITTED（待支付）；
     * 金额取订单后端计算金额；同一订单幂等返回已有支付单。</p>
     *
     * @param orderId 业务订单ID
     * @param user    当前用户
     * @return 支付状态
     */
    PayStatusVO createPayOrder(Long orderId, User user);

    /**
     * 查询支付状态（前端轮询）
     *
     * <p>归属校验：仅支付单所属订单的下单用户可查询，越权返回 404。</p>
     *
     * @param payNo 支付单号
     * @param user  当前登录用户
     * @return 支付状态
     */
    PayStatusVO queryStatus(String payNo, User user);

    /**
     * 支付确认（模拟支付密码校验 + 触发支付结果回调）
     *
     * @param payNo      支付单号
     * @param payPassword 6 位支付密码（演示密码 123456）
     * @param payType    支付方式（WECHAT/BALANCE）
     * @param user       当前用户（归属校验）
     * @return 支付状态
     */
    PayStatusVO confirmPay(String payNo, String payPassword, String payType, User user);

    /**
     * 支付结果回调处理（模拟第三方异步通知）
     *
     * <p>幂等设计：条件更新 UNPAID->PAID，重复通知不重复更新订单，
     * 仅累加 notify_count 留痕；核验支付单与订单金额一致。</p>
     * <p>归属校验：仅支付单所属订单的下单用户可触发，越权返回 404
     * （防止凭 payNo 将他人订单改为已支付）。</p>
     * <p>订单状态联动为条件更新：订单在支付单 UNPAID 期间被取消时，
     * 本次支付整体回滚，不会把已取消订单改成已支付。</p>
     *
     * @param payNo   支付单号
     * @param payType 支付方式（可空：回调未携带时保留支付单原值）
     * @param user    当前登录用户
     * @return 支付状态
     */
    PayStatusVO handleNotify(String payNo, String payType, User user);
}
