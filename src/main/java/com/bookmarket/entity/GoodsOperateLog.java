package com.bookmarket.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 商品操作日志实体类（对应数据表 goods_operate_log）
 *
 * <p>商家入库、修改商品、更新库存、上下架等全部操作留痕，支持后续追溯审计。</p>
 *
 * @author book-market
 */
@Data
public class GoodsOperateLog {

    /** 日志ID（主键自增） */
    private Long id;

    /** 操作人ID */
    private Long operatorId;

    /** 操作人名称（快照） */
    private String operatorName;

    /** 商品ID */
    private Long goodsId;

    /** 商品名称（快照） */
    private String goodsName;

    /** 操作类型：CREATE入库 / UPDATE修改 / STOCK库存 / ON_SHELL上架 / OFF_SHELL下架 / DELETE删除 */
    private String action;

    /** 操作详情（如：库存 10 -> 25） */
    private String detail;

    /** 操作时间 */
    private LocalDateTime createTime;
}
