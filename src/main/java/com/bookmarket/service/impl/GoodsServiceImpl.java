package com.bookmarket.service.impl;

import com.bookmarket.dto.GoodsForm;
import com.bookmarket.dto.GoodsSearchParam;
import com.bookmarket.entity.BookGoods;
import com.bookmarket.entity.User;
import com.bookmarket.exception.BizException;
import com.bookmarket.mapper.BookGoodsMapper;
import com.bookmarket.service.GoodsService;
import com.bookmarket.service.OperateLogService;
import com.bookmarket.util.PageResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 二手书商品业务层实现类
 *
 * <p>实现商品管理全生命周期：入库、修改、库存更新、上下架、删除、
 * 多条件检索。所有写操作同步记录操作日志（操作留痕可追溯），
 * 商家仅能操作本人商品（管理员除外）。</p>
 *
 * @author book-market
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GoodsServiceImpl implements GoodsService {

    /** 商品 Mapper（构造器注入） */
    private final BookGoodsMapper goodsMapper;

    /** 操作日志服务（构造器注入） */
    private final OperateLogService operateLogService;

    /** AI 图书索引服务（商品变更时增量维护检索索引） */
    private final com.bookmarket.service.AiBookIndexService aiBookIndexService;

    /**
     * 多条件组合检索商品（成色/价格区间/分类/关键字 + 排序 + 分页）
     *
     * @param param 检索参数
     * @return 分页结果
     */
    @Override
    public PageResult<BookGoods> search(GoodsSearchParam param) {
        // 1. 价格区间合法性校验：下限不得大于上限
        if (param.getMinPrice() != null && param.getMaxPrice() != null
                && param.getMinPrice().compareTo(param.getMaxPrice()) > 0) {
            throw new BizException(400, "价格区间不合法：最低价不能大于最高价");
        }
        // 2. 统计总条数 + 分页查询列表
        long total = goodsMapper.selectCount(param);
        List<BookGoods> list = goodsMapper.selectList(param);
        return new PageResult<>(param.getPage(), param.getSafePageSize(), total, list);
    }

    /**
     * 查询商品详情
     *
     * @param id 商品ID
     * @return 商品详情
     */
    @Override
    public BookGoods getDetail(Long id) {
        BookGoods goods = goodsMapper.selectById(id);
        if (goods == null) {
            throw new BizException(404, "商品不存在或已删除");
        }
        return goods;
    }

    /**
     * 查询指定商家的全部商品（商家后台管理列表）
     *
     * @param merchantId 商家ID
     * @return 商品列表
     */
    @Override
    public List<BookGoods> listByMerchant(Long merchantId) {
        return goodsMapper.selectByMerchantId(merchantId);
    }

    /**
     * 分页查询商家商品（后台管理列表，支持关键字筛选，服务端 LIMIT 分页）
     *
     * @param merchantId 商家ID
     * @param keyword    检索关键字（可空）
     * @param page       页码
     * @param pageSize   每页条数
     * @return 分页结果
     */
    @Override
    public PageResult<BookGoods> pageByMerchant(Long merchantId, String keyword, int page, int pageSize) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(100, Math.max(1, pageSize));
        String safeKeyword = keyword == null || keyword.isBlank() ? null : keyword.trim();
        long total = goodsMapper.countByMerchant(merchantId, safeKeyword);
        List<BookGoods> list = goodsMapper.selectPageByMerchant(merchantId, safeKeyword,
                (safePage - 1) * safeSize, safeSize);
        return new PageResult<>(safePage, safeSize, total, list);
    }

    /**
     * 批量查询商品（购物车/下单校验用）
     *
     * @param ids 商品ID列表
     * @return 商品列表
     */
    @Override
    public List<BookGoods> selectByIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return goodsMapper.selectByIds(ids);
    }

    /**
     * 商家商品入库（新增商品）
     *
     * @param form     商品表单
     * @param operator 操作人
     * @return 新增商品ID
     */
    @Override
    public Long create(GoodsForm form, User operator) {
        // 1. 表单 -> 实体（库存取入库初始值，销量从 0 开始）
        BookGoods goods = new BookGoods();
        fillBasicFields(goods, form);
        goods.setStock(form.getStock());
        goods.setSales(0);
        goods.setStatus(form.getStatus() == null ? 1 : form.getStatus());
        goods.setMerchantId(operator.getId());
        goods.setIsDeleted(0);
        // 2. 持久化入库
        goodsMapper.insert(goods);
        // 2.1 增量维护 AI 检索索引（新书即时可被 AI 检索到）
        aiBookIndexService.index(goods);
        // 3. 操作日志留痕（CREATE 入库）
        operateLogService.record(operator, goods.getId(), goods.getName(), "CREATE",
                String.format("商品入库：%s，定价 %s 元，初始库存 %d", goods.getName(), goods.getPrice(), goods.getStock()));
        log.info("商品入库成功：id={}, name={}, merchantId={}", goods.getId(), goods.getName(), operator.getId());
        return goods.getId();
    }

    /**
     * 修改商品信息（库存不在本方法修改，走 updateStock 专职接口）
     *
     * @param form     商品表单
     * @param operator 操作人
     */
    @Override
    public void update(GoodsForm form, User operator) {
        // 1. 商品存在性校验
        BookGoods old = getDetail(form.getId());
        // 2. 归属校验：商家仅可修改自己的商品，管理员可修改全部
        checkOwnership(old, operator);
        // 3. 覆盖基础字段并更新
        fillBasicFields(old, form);
        goodsMapper.update(old);
        // 3.1 增量维护 AI 检索索引（商品信息变更后检索结果实时准确）
        aiBookIndexService.index(old);
        // 4. 操作日志留痕（UPDATE 修改）
        operateLogService.record(operator, old.getId(), old.getName(), "UPDATE",
                "修改商品信息：定价 " + old.getPrice() + " 元，成色 " + old.getConditionGradeName());
    }

    /**
     * 更新库存（商家库存管理）
     *
     * @param id       商品ID
     * @param stock    目标库存
     * @param operator 操作人
     */
    @Override
    public void updateStock(Long id, Integer stock, User operator) {
        // 1. 参数校验
        if (stock == null || stock < 0 || stock > 9999) {
            throw new BizException(400, "库存必须在 0~9999 之间");
        }
        // 2. 商品存在性 + 归属校验
        BookGoods old = getDetail(id);
        checkOwnership(old, operator);
        // 3. 更新库存
        goodsMapper.updateStock(id, stock);
        // 4. 操作日志留痕（STOCK 库存变更，记录变更前后值）
        operateLogService.record(operator, id, old.getName(), "STOCK",
                String.format("库存调整：%d -> %d", old.getStock(), stock));
    }

    /**
     * 更新商品上下架状态
     *
     * @param id       商品ID
     * @param status   1上架 0下架
     * @param operator 操作人
     */
    @Override
    public void updateStatus(Long id, Integer status, User operator) {
        // 1. 参数校验
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException(400, "上下架状态取值不合法");
        }
        // 2. 商品存在性 + 归属校验
        BookGoods old = getDetail(id);
        checkOwnership(old, operator);
        // 3. 更新状态
        goodsMapper.updateStatus(id, status);
        // 3.1 AI 索引同步：上架进索引 / 下架移出索引
        if (status != null && status == 1) {
            aiBookIndexService.index(old);
        } else {
            aiBookIndexService.remove(id);
        }
        // 4. 操作日志留痕（ON_SHELL 上架 / OFF_SHELL 下架）
        String action = status == 1 ? "ON_SHELL" : "OFF_SHELL";
        operateLogService.record(operator, id, old.getName(), action,
                status == 1 ? "商品上架" : "商品下架");
    }

    /**
     * 删除商品（逻辑删除）
     *
     * @param id       商品ID
     * @param operator 操作人
     */
    @Override
    public void delete(Long id, User operator) {
        BookGoods old = getDetail(id);
        checkOwnership(old, operator);
        goodsMapper.logicDelete(id);
        // AI 索引同步：删除商品移出检索索引
        aiBookIndexService.remove(id);
        operateLogService.record(operator, id, old.getName(), "DELETE", "删除商品：" + old.getName());
    }

    /* ==================== 私有辅助方法 ==================== */

    /**
     * 将表单基础字段填充到商品实体（不含库存/销量/归属等运行字段）
     *
     * @param goods 目标商品实体
     * @param form  商品表单
     */
    private void fillBasicFields(BookGoods goods, GoodsForm form) {
        goods.setName(form.getName());
        goods.setAuthor(form.getAuthor());
        goods.setPublisher(form.getPublisher());
        goods.setPrice(form.getPrice());
        goods.setConditionGrade(form.getConditionGrade());
        goods.setConditionDesc(form.getConditionDesc());
        goods.setCoverImage(form.getCoverImage());
        goods.setCategoryId(form.getCategoryId());
        goods.setDescription(form.getDescription());
        goods.setTags(form.getTags());
        goods.setSaleRule(form.getSaleRule());
        goods.setIsbn(form.getIsbn());
    }

    /**
     * 归属校验：商家仅可操作本人商品，管理员可操作全部
     *
     * @param goods    目标商品
     * @param operator 操作人
     */
    private void checkOwnership(BookGoods goods, User operator) {
        boolean isAdmin = "ADMIN".equals(operator.getRole());
        boolean isOwner = operator.getId() != null && operator.getId().equals(goods.getMerchantId());
        if (!isAdmin && !isOwner) {
            throw new BizException(403, "无权操作他人的商品");
        }
    }
}
