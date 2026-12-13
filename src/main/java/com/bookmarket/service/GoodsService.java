package com.bookmarket.service;

import com.bookmarket.dto.GoodsForm;
import com.bookmarket.dto.GoodsSearchParam;
import com.bookmarket.entity.BookGoods;
import com.bookmarket.entity.User;
import com.bookmarket.util.PageResult;

import java.util.List;

/**
 * 二手书商品业务层接口
 *
 * <p>覆盖商品管理全生命周期（入库/修改/库存/上下架/删除/检索/详情），
 * 所有写操作自动记录操作日志。</p>
 *
 * @author book-market
 */
public interface GoodsService {

    /**
     * 多条件组合检索商品（成色/价格区间/分类/关键字 + 排序 + 分页）
     *
     * @param param 检索参数
     * @return 分页结果
     */
    PageResult<BookGoods> search(GoodsSearchParam param);

    /**
     * 查询商品详情（不存在或已删除时抛业务异常）
     *
     * @param id 商品ID
     * @return 商品详情
     */
    BookGoods getDetail(Long id);

    /**
     * 查询指定商家的全部商品（商家后台管理列表）
     *
     * @param merchantId 商家ID
     * @return 商品列表
     */
    List<BookGoods> listByMerchant(Long merchantId);

    /**
     * 分页查询商家商品（后台管理列表，支持关键字筛选）
     *
     * @param merchantId 商家ID
     * @param keyword    检索关键字（书名/作者/出版社，可空）
     * @param page       页码
     * @param pageSize   每页条数
     * @return 分页结果
     */
    PageResult<BookGoods> pageByMerchant(Long merchantId, String keyword, int page, int pageSize);

    /**
     * 批量查询商品（购物车/下单校验用）
     *
     * @param ids 商品ID列表
     * @return 商品列表
     */
    List<BookGoods> selectByIds(List<Long> ids);

    /**
     * 商家商品入库（新增商品）+ 记录操作日志
     *
     * @param form     商品表单（已通过 @Valid 校验）
     * @param operator 操作人（商家/管理员）
     * @return 新增商品ID
     */
    Long create(GoodsForm form, User operator);

    /**
     * 修改商品信息 + 记录操作日志（商家仅可修改自己的商品）
     *
     * @param form     商品表单
     * @param operator 操作人
     */
    void update(GoodsForm form, User operator);

    /**
     * 更新库存 + 记录操作日志
     *
     * @param id       商品ID
     * @param stock    目标库存
     * @param operator 操作人
     */
    void updateStock(Long id, Integer stock, User operator);

    /**
     * 更新上下架状态 + 记录操作日志
     *
     * @param id     商品ID
     * @param status 1上架 0下架
     * @param operator 操作人
     */
    void updateStatus(Long id, Integer status, User operator);

    /**
     * 删除商品（逻辑删除）+ 记录操作日志
     *
     * @param id       商品ID
     * @param operator 操作人
     */
    void delete(Long id, User operator);
}
