package com.bookmarket.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 书评提交表单对象（DTO）
 *
 * <p>前端与后端双重校验（jakarta.validation 注解 + 页面 JS 校验）。</p>
 *
 * @author book-market
 */
@Data
public class ReviewForm {

    /** 被评价的商品ID */
    @NotNull(message = "商品ID不能为空")
    private Long goodsId;

    /** 评分：1~5 星 */
    @NotNull(message = "请选择评分星级")
    @Min(value = 1, message = "评分最低 1 星")
    @Max(value = 5, message = "评分最高 5 星")
    private Integer rating;

    /** 评价内容：5~500 字 */
    @NotBlank(message = "评价内容不能为空")
    @Size(min = 5, max = 500, message = "评价内容长度须在 5~500 个字符之间")
    private String content;
}
