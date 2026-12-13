package com.bookmarket.service;

import com.bookmarket.entity.GoodsOperateLog;
import com.bookmarket.entity.User;
import com.bookmarket.util.PageResult;

/**
 * 商品操作日志业务层接口
 *
 * <p>负责商家入库/修改/库存/上下架等操作的留痕与追溯查询。</p>
 *
 * @author book-market
 */
public interface OperateLogService {

    /**
     * 记录一条商品操作日志
     *
     * @param operator  操作人
     * @param goodsId   商品ID
     * @param goodsName 商品名称快照
     * @param action    操作类型（CREATE/UPDATE/STOCK/ON_SHELL/OFF_SHELL/DELETE）
     * @param detail    操作详情
     */
    void record(User operator, Long goodsId, String goodsName, String action, String detail);

    /**
     * 分页查询操作日志（支持按商品过滤）
     *
     * @param goodsId  商品ID（null 查全部）
     * @param page     页码
     * @param pageSize 每页大小
     * @return 分页结果
     */
    PageResult<GoodsOperateLog> queryPage(Long goodsId, int page, int pageSize);
}
