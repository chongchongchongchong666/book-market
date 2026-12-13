package com.bookmarket.service.impl;

import com.bookmarket.entity.BookGoods;
import com.bookmarket.entity.BrowseHistory;
import com.bookmarket.entity.SearchHistory;
import com.bookmarket.mapper.BookGoodsMapper;
import com.bookmarket.mapper.BrowseHistoryMapper;
import com.bookmarket.mapper.SearchHistoryMapper;
import com.bookmarket.service.HistoryService;
import com.bookmarket.util.PageResult;
import com.bookmarket.vo.BrowseHistoryVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 浏览/搜索历史业务层实现类
 *
 * @author book-market
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HistoryServiceImpl implements HistoryService {

    /** 浏览历史保留条数上限 */
    private static final int BROWSE_KEEP = 50;

    /** 搜索历史保留条数上限 */
    private static final int SEARCH_KEEP = 10;

    /** 浏览历史 Mapper */
    private final BrowseHistoryMapper browseHistoryMapper;

    /** 搜索历史 Mapper */
    private final SearchHistoryMapper searchHistoryMapper;

    /** 商品 Mapper（批量装配商品快照） */
    private final BookGoodsMapper goodsMapper;

    /**
     * 记录商品浏览（重复浏览只刷新时间并前移）
     *
     * @param userId  用户ID
     * @param goodsId 商品ID
     */
    @Override
    public void recordBrowse(Long userId, Long goodsId) {
        // 删除 + 重新插入：重复浏览自然前移且保持唯一约束
        browseHistoryMapper.deleteByUserAndGoods(userId, goodsId);
        BrowseHistory history = new BrowseHistory();
        history.setUserId(userId);
        history.setGoodsId(goodsId);
        browseHistoryMapper.insert(history);
        // 裁剪到最近 50 条，防止无限增长
        browseHistoryMapper.trim(userId, BROWSE_KEEP);
    }

    /**
     * 记录搜索关键词（重复搜索只刷新时间并前移）
     *
     * @param userId  用户ID
     * @param keyword 搜索关键词
     */
    @Override
    public void recordSearch(Long userId, String keyword) {
        String kw = keyword == null ? "" : keyword.trim();
        if (kw.isEmpty()) {
            return;
        }
        // 关键词长度上限（与检索接口限制对齐）
        if (kw.length() > 50) {
            kw = kw.substring(0, 50);
        }
        searchHistoryMapper.deleteByUserAndKeyword(userId, kw);
        SearchHistory history = new SearchHistory();
        history.setUserId(userId);
        history.setKeyword(kw);
        searchHistoryMapper.insert(history);
        // 仅保留最近 10 条（含刚插入的一条）
        List<SearchHistory> all = searchHistoryMapper.selectByUserId(userId);
        for (int i = SEARCH_KEEP; i < all.size(); i++) {
            searchHistoryMapper.deleteByUserAndKeyword(userId, all.get(i).getKeyword());
        }
    }

    /**
     * 分页查询浏览历史（含商品快照）
     *
     * @param userId   用户ID
     * @param page     页码
     * @param pageSize 每页条数
     * @return 浏览历史分页结果
     */
    @Override
    public PageResult<BrowseHistoryVO> pageBrowse(Long userId, int page, int pageSize) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(50, Math.max(1, pageSize));
        long total = browseHistoryMapper.countByUser(userId);
        List<BrowseHistory> histories = browseHistoryMapper.selectPageByUser(userId, (safePage - 1) * safeSize, safeSize);
        // 批量装配商品快照（一次查询 + Map 映射，消除 N+1）
        List<Long> goodsIds = histories.stream().map(BrowseHistory::getGoodsId).distinct().toList();
        Map<Long, BookGoods> goodsMap = goodsIds.isEmpty() ? Map.of()
                : goodsMapper.selectByIds(goodsIds).stream()
                        .collect(Collectors.toMap(BookGoods::getId, Function.identity()));
        List<BrowseHistoryVO> list = histories.stream().map(h -> {
            BrowseHistoryVO vo = new BrowseHistoryVO();
            vo.setGoodsId(h.getGoodsId());
            vo.setBrowseTime(h.getBrowseTime());
            // 商品已删除/下架时保留记录，页面展示「商品已失效」占位
            vo.setGoods(goodsMap.get(h.getGoodsId()));
            return vo;
        }).toList();
        return new PageResult<>(safePage, safeSize, total, list);
    }

    /**
     * 查询最近搜索关键词
     *
     * @param userId 用户ID
     * @return 搜索记录列表（最多 10 条）
     */
    @Override
    public List<SearchHistory> listSearches(Long userId) {
        List<SearchHistory> all = searchHistoryMapper.selectByUserId(userId);
        return all.size() > SEARCH_KEEP ? all.subList(0, SEARCH_KEEP) : all;
    }

    /**
     * 删除单条搜索记录
     *
     * @param userId  用户ID
     * @param keyword 关键词
     */
    @Override
    public void deleteSearch(Long userId, String keyword) {
        searchHistoryMapper.deleteByUserAndKeyword(userId, keyword);
    }

    /**
     * 清空浏览历史
     *
     * @param userId 用户ID
     */
    @Override
    public void clearBrowse(Long userId) {
        browseHistoryMapper.clearByUser(userId);
    }

    /**
     * 清空搜索历史
     *
     * @param userId 用户ID
     */
    @Override
    public void clearSearches(Long userId) {
        searchHistoryMapper.clearByUser(userId);
    }
}
