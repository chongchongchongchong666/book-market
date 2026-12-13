package com.bookmarket.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * PDF 导入上架提交表单（DTO）
 *
 * <p>承载「任务ID + 完整商品信息」的上架提交：
 * 商品字段复用 {@link GoodsForm} 的全套校验规则（级联校验），
 * 确保导入上架与手工入库的商品数据质量一致。</p>
 *
 * @author book-market
 */
@Data
public class PdfPublishForm {

    /** 导入任务ID */
    @NotNull(message = "导入任务ID不能为空")
    private Long taskId;

    /** 商品信息（级联触发 GoodsForm 全量字段校验） */
    @Valid
    @NotNull(message = "商品信息不能为空")
    private GoodsForm goods;
}
