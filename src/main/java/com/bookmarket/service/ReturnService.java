package com.bookmarket.service;

import com.bookmarket.entity.ReturnOrder;
import com.bookmarket.entity.User;
import com.bookmarket.util.PageResult;

/**
 * 退货退款业务层接口
 *
 * <p>覆盖「用户提交退货申请（原因+凭证）→ 流水管理员审核（通过/驳回）
 * → 审核通过自动退款 → 订单状态与库存联动 → 退货流水留档」全链路。</p>
 *
 * @author book-market
 */
public interface ReturnService {

    /**
     * 提交退货退款申请
     *
     * @param orderId  订单ID
     * @param reason   退货原因
     * @param evidence 退货凭证图片地址（可空）
     * @param user     当前用户
     * @return 退货单实体（待审核）
     */
    ReturnOrder apply(Long orderId, String reason, String evidence, User user);

    /**
     * 审核退货申请（流水管理员专属）
     *
     * <p>审核通过：自动触发退款（支付单置 REFUNDED）→ 订单置 RETURNED
     * → 库存回增 + 销量回减；驳回：仅记录审核结果。</p>
     *
     * @param returnId 退货单ID
     * @param approve  是否通过
     * @param remark   审核备注
     * @param operator 审核人（流水管理员）
     */
    void audit(Long returnId, boolean approve, String remark, User operator);

    /**
     * 分页查询退货流水（审核列表）
     *
     * @param status   状态过滤（可空）
     * @param page     页码
     * @param pageSize 每页条数
     * @return 分页结果
     */
    PageResult<ReturnOrder> listPage(String status, int page, int pageSize);

    /**
     * 分页查询用户的退货申请（我的退货）
     *
     * @param userId   用户ID
     * @param page     页码
     * @param pageSize 每页条数
     * @return 分页结果
     */
    PageResult<ReturnOrder> listByUser(Long userId, int page, int pageSize);
}
