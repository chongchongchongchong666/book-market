package com.bookmarket.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 订单提交表单对象（DTO）
 *
 * <p>前端仅提交「勾选的购物车记录ID + 收货信息」，
 * 订单金额由后端按商品库内价格统一计算，前端传递的任何金额均不被信任。</p>
 *
 * @author book-market
 */
@Data
public class OrderSubmitForm {

    /** 勾选结算的购物车记录ID列表（批量结算） */
    @NotEmpty(message = "请选择要结算的商品")
    private List<Long> cartItemIds;

    /** 收货人：2~15 字 */
    @Size(min = 2, max = 15, message = "收货人姓名须在 2~15 个字符之间")
    private String receiverName;

    /** 联系电话 */
    @Size(max = 20, message = "电话格式不正确")
    private String receiverPhone;

    /** 收货地址 */
    @Size(max = 200, message = "收货地址不能超过 200 个字符")
    private String receiverAddress;
}
