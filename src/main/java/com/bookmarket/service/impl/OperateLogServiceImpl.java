package com.bookmarket.service.impl;

import com.bookmarket.entity.GoodsOperateLog;
import com.bookmarket.entity.User;
import com.bookmarket.mapper.GoodsOperateLogMapper;
import com.bookmarket.service.OperateLogService;
import com.bookmarket.util.PageResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 商品操作日志业务层实现类
 *
 * @author book-market
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OperateLogServiceImpl implements OperateLogService {

    /** 操作日志 Mapper（构造器注入） */
    private final GoodsOperateLogMapper logMapper;

    /**
     * 记录一条商品操作日志
     *
     * @param operator  操作人
     * @param goodsId   商品ID
     * @param goodsName 商品名称快照
     * @param action    操作类型
     * @param detail    操作详情
     */
    @Override
    public void record(User operator, Long goodsId, String goodsName, String action, String detail) {
        GoodsOperateLog operateLog = new GoodsOperateLog();
        operateLog.setOperatorId(operator.getId());
        operateLog.setOperatorName(operator.getNickname() != null ? operator.getNickname() : operator.getUsername());
        operateLog.setGoodsId(goodsId);
        operateLog.setGoodsName(goodsName);
        operateLog.setAction(action);
        operateLog.setDetail(detail);
        logMapper.insert(operateLog);
        log.info("商品操作留痕：operator={}, goodsId={}, action={}, detail={}",
                operateLog.getOperatorName(), goodsId, action, detail);
    }

    /**
     * 分页查询操作日志
     *
     * @param goodsId  商品ID（null 查全部）
     * @param page     页码
     * @param pageSize 每页大小
     * @return 分页结果
     */
    @Override
    public PageResult<GoodsOperateLog> queryPage(Long goodsId, int page, int pageSize) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(pageSize, 1), 50);
        long total = logMapper.count(goodsId);
        List<GoodsOperateLog> list = logMapper.selectPage(goodsId, (safePage - 1) * safeSize, safeSize);
        return new PageResult<>(safePage, safeSize, total, list);
    }
}
