package com.bookmarket.mapper;

import com.bookmarket.dto.GoodsSearchParam;
import com.bookmarket.entity.BookGoods;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 二手书商品 Mapper（DAO 层）
 *
 * <p>复杂动态检索 SQL 映射在 resources/mapper/BookGoodsMapper.xml 中维护，
 * 包含关键字/成色/价格区间/分类的组合筛选、排序与分页。</p>
 *
 * @author book-market
 */
@Mapper
public interface BookGoodsMapper {

    /**
     * 统计检索结果总条数（分页计算总页数）
     *
     * @param param 检索参数
     * @return 总条数
     */
    long selectCount(GoodsSearchParam param);

    /**
     * 分页检索商品列表（多条件组合筛选 + 排序）
     *
     * @param param 检索参数（含 offset/limit）
     * @return 商品列表
     */
    List<BookGoods> selectList(GoodsSearchParam param);

    /**
     * 按商品ID查询（逻辑删除与下架商品除外）
     *
     * @param id 商品ID
     * @return 商品实体
     */
    BookGoods selectById(@Param("id") Long id);

    /**
     * 按商品ID批量查询（购物车/下单校验用，不过滤下架状态）
     *
     * @param ids 商品ID列表
     * @return 商品列表
     */
    List<BookGoods> selectByIds(@Param("ids") List<Long> ids);

    /**
     * 查询全部在售商品（AI 图书索引构建数据源）
     *
     * @return 在售商品列表
     */
    List<BookGoods> selectAllOnSale();

    /**
     * 查询指定商家的全部商品（含下架，商家后台管理用）
     *
     * @param merchantId 商家ID
     * @return 商品列表
     */
    List<BookGoods> selectByMerchantId(@Param("merchantId") Long merchantId);

    /**
     * 统计商家商品总数（后台分页，支持关键字筛选）
     *
     * @param merchantId 商家ID
     * @param keyword    检索关键字（书名/作者/出版社，可空）
     * @return 总条数
     */
    long countByMerchant(@Param("merchantId") Long merchantId, @Param("keyword") String keyword);

    /**
     * 分页查询商家商品（后台管理列表，含下架，支持关键字筛选）
     *
     * @param merchantId 商家ID
     * @param keyword    检索关键字（可空）
     * @param offset     偏移量
     * @param limit      每页条数
     * @return 商品列表
     */
    List<BookGoods> selectPageByMerchant(@Param("merchantId") Long merchantId, @Param("keyword") String keyword,
                                         @Param("offset") int offset, @Param("limit") int limit);

    /**
     * 新增商品（商家入库）
     *
     * @param goods 商品实体
     * @return 影响行数
     */
    int insert(BookGoods goods);

    /**
     * 修改商品信息
     *
     * @param goods 商品实体
     * @return 影响行数
     */
    int update(BookGoods goods);

    /**
     * 条件扣减库存（下单时调用，防超卖核心）
     *
     * <p>UPDATE book_goods SET stock = stock - #{count}, sales = sales + #{count}
     * WHERE id = #{id} AND stock &gt;= #{count} —— 受影响行数为 0 即库存不足。</p>
     *
     * @param id    商品ID
     * @param count 扣减数量
     * @return 影响行数（0 表示库存不足）
     */
    int deductStock(@Param("id") Long id, @Param("count") Integer count);

    /**
     * 回增库存（下单失败回滚补偿/商家入库增加库存/退货退款回补）
     *
     * @param id    商品ID
     * @param count 增加数量
     * @return 影响行数
     */
    int increaseStock(@Param("id") Long id, @Param("count") Integer count);

    /**
     * 销量回减（退货退款时同步修正销量，下限 0 防负数）
     *
     * @param id    商品ID
     * @param count 回减数量
     * @return 影响行数
     */
    int decreaseSales(@Param("id") Long id, @Param("count") Integer count);

    /**
     * 更新库存绝对值（商家库存管理）
     *
     * @param id    商品ID
     * @param stock 目标库存
     * @return 影响行数
     */
    int updateStock(@Param("id") Long id, @Param("stock") Integer stock);

    /**
     * 更新商品上下架状态
     *
     * @param id     商品ID
     * @param status 1上架 0下架
     * @return 影响行数
     */
    int updateStatus(@Param("id") Long id, @Param("status") Integer status);

    /**
     * 逻辑删除商品（is_deleted 置 1）
     *
     * @param id 商品ID
     * @return 影响行数
     */
    int logicDelete(@Param("id") Long id);
}
