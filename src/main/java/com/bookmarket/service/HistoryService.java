package com.bookmarket.service;

import com.bookmarket.entity.SearchHistory;
import com.bookmarket.util.PageResult;
import com.bookmarket.vo.BrowseHistoryVO;

import java.util.List;

/**
 * 浏览/搜索历史业务层接口
 *
 * <p>个人用户端足迹：浏览商品自动记录（重复浏览只刷新时间，保留最近 50 条）；
 * 搜索关键词自动记录（重复搜索只刷新时间，保留最近 10 条），支持一键复用与清空。</p>
 *
 * @author book-market
 */
public interface HistoryService {

    /**
     * 记录商品浏览（登录用户浏览商品详情时调用，幂等）
     *
     * @param userId  用户ID
     * @param goodsId 商品ID
     */
    void recordBrowse(Long userId, Long goodsId);

    /**
     * 记录搜索关键词（登录用户搜索商品时调用，幂等）
     *
     * @param userId  用户ID
     * @param keyword 搜索关键词
     */
    void recordSearch(Long userId, String keyword);

    /**
     * 分页查询浏览历史（含商品快照，按最近浏览时间倒序）
     *
     * @param userId   用户ID
     * @param page     页码（从 1 开始）
     * @param pageSize 每页条数
     * @return 浏览历史分页结果
     */
    PageResult<BrowseHistoryVO> pageBrowse(Long userId, int page, int pageSize);

    /**
     * 查询最近搜索关键词（搜索框快捷复用，最多 10 条）
     *
     * @param userId 用户ID
     * @return 搜索记录列表（按时间倒序）
     */
    List<SearchHistory> listSearches(Long userId);

    /**
     * 删除单条搜索记录
     *
     * @param userId  用户ID
     * @param keyword 关键词
     */
    void deleteSearch(Long userId, String keyword);

    /**
     * 清空浏览历史
     *
     * @param userId 用户ID
     */
    void clearBrowse(Long userId);

    /**
     * 清空搜索历史
     *
     * @param userId 用户ID
     */
    void clearSearches(Long userId);
}
