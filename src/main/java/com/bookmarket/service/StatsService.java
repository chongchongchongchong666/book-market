package com.bookmarket.service;

import jakarta.servlet.http.HttpServletResponse;

import java.util.List;
import java.util.Map;

/**
 * 流水统计业务层接口（流水管理员专属）
 *
 * <p>统计口径全部从订单/退货流水表实时聚合（无缓存无估算，误差率 0），
 * 支持按日/周/月周期筛选、雷达图五维度运营指标、Excel 报表导出。</p>
 *
 * @author book-market
 */
public interface StatsService {

    /**
     * 按自然日统计销售数据（订单总量/实际销售金额/已完成订单数/退货退款订单数）
     *
     * @param start 开始日期（yyyy-MM-dd，含）
     * @param end   结束日期（yyyy-MM-dd，不含）
     * @return 按日统计行
     */
    List<Map<String, Object>> dailyStats(String start, String end);

    /**
     * 周期图书销量榜（销量最高 / 最低书籍）
     *
     * @param start 开始日期（含）
     * @param end   结束日期（不含）
     * @param top   返回条数
     * @return {top: [销量最高], bottom: [销量最低]}，含书名/ISBN/销售数量/销售金额
     */
    Map<String, Object> salesRank(String start, String end, int top);

    /**
     * 雷达图五维度运营指标（销售金额/订单量/用户复购率/库存周转效率/退货率）
     *
     * @param start 开始日期（含）
     * @param end   结束日期（不含）
     * @return 五维度归一化分值（0~100，统一「越高越好」方向）+ 原始指标
     */
    Map<String, Object> radar(String start, String end);

    /**
     * 导出周期统计报表为 Excel（Sheet1 每日销售统计 / Sheet2 图书销量榜）
     *
     * @param start    开始日期（含）
     * @param end      结束日期（不含）
     * @param response HTTP 响应（输出 Excel 下载流）
     */
    void exportExcel(String start, String end, HttpServletResponse response);

    /**
     * 用户维度购买分组列表（流水管理员查询：每位用户的订单数/消费总额/联系方式）
     *
     * @param start 开始日期（含）
     * @param end   结束日期（不含）
     * @return 用户购买分组行
     */
    List<Map<String, Object>> purchaseUsers(String start, String end);

    /**
     * 单个用户的图书购买明细（单价/数量/小计=单价×数量/用户信息/订单号/创建时间）
     *
     * @param userId 用户ID
     * @param start  开始日期（含）
     * @param end    结束日期（不含）
     * @return 该用户购买明细行（一行一书）
     */
    List<Map<String, Object>> userPurchases(Long userId, String start, String end);

    /**
     * 按单个用户维度导出独立 Excel 明细表（一位用户一份文件）
     *
     * @param userId   用户ID
     * @param start    开始日期（含）
     * @param end      结束日期（不含）
     * @param response HTTP 响应（Excel 下载流）
     */
    void exportUserExcel(Long userId, String start, String end, HttpServletResponse response);

    /**
     * 全量用户明细导出（ZIP 拆分打包：每位用户一份独立 Excel，不合并）
     *
     * @param start    开始日期（含）
     * @param end      结束日期（不含）
     * @param response HTTP 响应（ZIP 下载流）
     */
    void exportAllUsersZip(String start, String end, HttpServletResponse response);
}
