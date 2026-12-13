package com.bookmarket.dto;

import jakarta.validation.constraints.*;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 商品表单对象（DTO）
 *
 * <p>用于商品「新增入库 / 修改」表单提交，承载完整的前端与后端双重校验规则：
 * 后端通过 jakarta.validation 注解做参数校验，前端 JS 使用相同规则做即时校验。</p>
 *
 * @author book-market
 */
@Data
public class GoodsForm {

    /** 商品ID（修改时必传，新增时不传） */
    private Long id;

    /** 商品名称（书名）：2~50 字 */
    @NotBlank(message = "商品名称不能为空")
    @Size(min = 2, max = 50, message = "商品名称长度须在 2~50 个字符之间")
    private String name;

    /** 作者：2~30 字 */
    @NotBlank(message = "作者不能为空")
    @Size(min = 2, max = 30, message = "作者长度须在 2~30 个字符之间")
    private String author;

    /** 出版社：2~50 字 */
    @NotBlank(message = "出版社不能为空")
    @Size(min = 2, max = 50, message = "出版社长度须在 2~50 个字符之间")
    private String publisher;

    /** 售价：必须大于 0 且不超过 99999，最多两位小数 */
    @NotNull(message = "价格不能为空")
    @DecimalMin(value = "0.01", message = "价格必须大于 0")
    @DecimalMax(value = "99999.00", message = "价格不能超过 99999 元")
    private BigDecimal price;

    /** 成色等级：NEW全新 / LIKE_NEW九成新 / GOOD八成新 / FAIR七成新及以下 */
    @NotBlank(message = "成色等级不能为空")
    @Pattern(regexp = "NEW|LIKE_NEW|GOOD|FAIR", message = "成色等级取值不合法")
    private String conditionGrade;

    /** 成色描述：5~200 字，需说明划线/笔记/破损情况 */
    @NotBlank(message = "成色描述不能为空")
    @Size(min = 5, max = 200, message = "成色描述长度须在 5~200 个字符之间")
    private String conditionDesc;

    /** 封面图片地址：必填 */
    @NotBlank(message = "封面图片不能为空")
    private String coverImage;

    /** 所属分类ID：必填 */
    @NotNull(message = "请选择书籍分类")
    @Min(value = 1, message = "请选择书籍分类")
    private Long categoryId;

    /** 库存数量：0~9999 */
    @NotNull(message = "库存不能为空")
    @Min(value = 0, message = "库存不能为负数")
    @Max(value = 9999, message = "库存不能超过 9999")
    private Integer stock;

    /** 商品详细描述：最多 500 字（选填） */
    @Size(max = 500, message = "商品描述不能超过 500 个字符")
    private String description;

    /** 商品标签：逗号分隔，最多 200 字（选填，PDF 导入上架编辑） */
    @Size(max = 200, message = "商品标签不能超过 200 个字符")
    private String tags;

    /** 销售规则说明：最多 200 字（选填，如电子书虚拟发货） */
    @Size(max = 200, message = "销售规则不能超过 200 个字符")
    private String saleRule;

    /** ISBN 图书标准书号：最多 20 字（选填，统计报表展示） */
    @Size(max = 20, message = "ISBN 不能超过 20 个字符")
    private String isbn;

    /** 上下架状态：1上架 0下架（默认上架） */
    private Integer status;
}
