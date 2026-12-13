package com.bookmarket.dto;

import lombok.Data;

/**
 * 本地购物车合并项表单（DTO）
 *
 * <p>用于「本地与服务端购物车双向同步」：登录时前端将 localStorage 中
 * 暂存的购物车数据批量合并到服务端。</p>
 *
 * @author book-market
 */
@Data
public class CartMergeItemForm {

    /** 商品ID */
    private Long goodsId;

    /** 本地暂存的购买数量 */
    private Integer count;
}
