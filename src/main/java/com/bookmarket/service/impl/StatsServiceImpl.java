package com.bookmarket.service.impl;

import com.bookmarket.exception.BizException;
import com.bookmarket.mapper.StatsMapper;
import com.bookmarket.service.StatsService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 流水统计业务层实现类
 *
 * <p>统计口径（误差率 0 保障）：全部指标从订单流水（order_info/order_item）
 * 与退货流水（return_order）实时聚合，与库存变动同源同步；
 * 退货订单在销售金额与销量中实时剔除（净口径）。</p>
 *
 * @author book-market
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StatsServiceImpl implements StatsService {

    /** 统计 Mapper（聚合查询） */
    private final StatsMapper statsMapper;

    /** 聚合列别名归一化表（小写 -> 驼峰）：H2 DATABASE_TO_LOWER 与 MySQL 列名大小写差异兜底 */
    private static final Map<String, String> COLUMN_ALIASES = Map.ofEntries(
            Map.entry("statdate", "statDate"),
            Map.entry("ordercount", "orderCount"),
            Map.entry("salesamount", "salesAmount"),
            Map.entry("completedcount", "completedCount"),
            Map.entry("returncount", "returnCount"),
            Map.entry("salecount", "saleCount"),
            Map.entry("saleamount", "saleAmount"),
            Map.entry("name", "name"),
            Map.entry("isbn", "isbn"),
            Map.entry("usercount", "userCount"),
            Map.entry("repeatusercount", "repeatUserCount"),
            Map.entry("createtime", "createTime"),
            Map.entry("orderno", "orderNo"),
            Map.entry("goodsname", "goodsName"),
            Map.entry("quantity", "quantity"),
            Map.entry("price", "price"),
            Map.entry("itemamount", "itemAmount"),
            Map.entry("orderamount", "orderAmount"),
            Map.entry("username", "userName"),
            Map.entry("receiverphone", "receiverPhone"),
            Map.entry("receiveraddress", "receiverAddress"),
            Map.entry("paidamount", "paidAmount"),
            Map.entry("orderstatus", "orderStatus"),
            Map.entry("userid", "userId"),
            Map.entry("userphone", "userPhone"),
            Map.entry("useraddress", "userAddress"),
            Map.entry("totalamount", "totalAmount"));

    /* ==================== 雷达图基准常量（归一化满分目标值） ==================== */

    /** 销售金额满分基准（周期 5000 元） */
    private static final double RADAR_AMOUNT_BASE = 5000.0;

    /** 订单量满分基准（周期 50 单） */
    private static final double RADAR_ORDER_BASE = 50.0;

    /**
     * 按自然日统计销售数据
     *
     * @param start 开始日期（含）
     * @param end   结束日期（不含）
     * @return 按日统计行
     */
    @Override
    public List<Map<String, Object>> dailyStats(String start, String end) {
        checkRange(start, end);
        List<Map<String, Object>> rows = statsMapper.dailyStats(start + " 00:00:00", end + " 00:00:00");
        rows.replaceAll(this::normalize);
        return rows;
    }

    /**
     * 周期图书销量榜（销量最高/最低）
     *
     * @param start 开始日期（含）
     * @param end   结束日期（不含）
     * @param top   返回条数
     * @return top/bottom 双榜
     */
    @Override
    public Map<String, Object> salesRank(String start, String end, int top) {
        checkRange(start, end);
        int safeTop = Math.min(20, Math.max(1, top));
        List<Map<String, Object>> topList = statsMapper.bookSalesRank(start + " 00:00:00", end + " 00:00:00", safeTop, false);
        topList.replaceAll(this::normalize);
        // 销量最低榜：仅统计有成交的图书（过滤零销量无意义行）
        List<Map<String, Object>> bottomAll = statsMapper.bookSalesRank(start + " 00:00:00", end + " 00:00:00", 50, true);
        bottomAll.replaceAll(this::normalize);
        List<Map<String, Object>> bottomList = new ArrayList<>();
        for (Map<String, Object> row : bottomAll) {
            if (toLong(row.get("saleCount")) > 0) {
                bottomList.add(row);
            }
            if (bottomList.size() >= safeTop) {
                break;
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("top", topList);
        result.put("bottom", bottomList);
        return result;
    }

    /**
     * 雷达图五维度运营指标（图形半径为统一「越高越好」方向的 0~100 分值，
     * 维度标签 display 为真实业务值，保证与统计卡口径一致）
     *
     * <p>维度口径（display=真实值 / value=图形分值）：</p>
     * <ul>
     *   <li>销售金额：display=周期净销售额；value=净销售额 / 满分基准 5000 元；</li>
     *   <li>订单量：display=周期订单数；value=订单数 / 满分基准 50 单；</li>
     *   <li>用户复购率：display=value=复购用户（≥2 单）占比百分数；</li>
     *   <li>库存周转效率：display=value=周期净销量 / 当前在售总库存 百分数；</li>
     *   <li>退货率：display=周期退货订单占比百分数（真实口径）；value=100-退货率（反向健康度得分）。</li>
     * </ul>
     *
     * @param start 开始日期（含）
     * @param end   结束日期（不含）
     * @return 五维度分值 + 原始指标
     */
    @Override
    public Map<String, Object> radar(String start, String end) {
        checkRange(start, end);
        String from = start + " 00:00:00";
        String to = end + " 00:00:00";
        // 1. 订单侧指标
        Map<String, Object> orderMetrics = normalize(statsMapper.radarOrderMetrics(from, to));
        double salesAmount = toDouble(orderMetrics.get("salesAmount"));
        long orderCount = toLong(orderMetrics.get("orderCount"));
        long returnCount = toLong(orderMetrics.get("returnCount"));
        // 2. 用户复购指标
        Map<String, Object> userMetrics = normalize(statsMapper.radarUserMetrics(from, to));
        long userCount = toLong(userMetrics.get("userCount"));
        long repeatUserCount = toLong(userMetrics.get("repeatUserCount"));
        // 3. 库存周转指标
        long salesQty = statsMapper.periodSalesQty(from, to);
        long totalStock = statsMapper.totalStock();
        // 4. 五维度归一化分值（0~100，统一越高越好；标签 display 为真实业务值，口径可解释）
        List<Map<String, Object>> dimensions = new ArrayList<>();
        double repeatRatePct = userCount == 0 ? 0 : repeatUserCount * 100.0 / userCount;
        double turnRatePct = totalStock == 0 ? 0 : salesQty * 100.0 / totalStock;
        double returnRatePct = orderCount == 0 ? 0 : returnCount * 100.0 / orderCount;
        dimensions.add(dim("销售金额", score(salesAmount, RADAR_AMOUNT_BASE), String.format("¥%.2f", salesAmount)));
        dimensions.add(dim("订单量", score(orderCount, RADAR_ORDER_BASE), orderCount + "单"));
        dimensions.add(dim("用户复购率", userCount == 0 ? 0 : score(repeatUserCount, userCount), String.format("%.1f%%", repeatRatePct)));
        dimensions.add(dim("库存周转效率", totalStock == 0 ? 0 : score(salesQty, totalStock), String.format("%.1f%%", turnRatePct)));
        // 退货率：图形半径用反向健康度得分（100-退货率%，保证「越高越好」形状语义），标签展示真实退货率
        dimensions.add(dim("退货率", clamp(100 - returnRatePct), String.format("%.1f%%", returnRatePct)));
        // 5. 原始指标（看板数字展示，保证口径可解释）
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("salesAmount", BigDecimal.valueOf(salesAmount).setScale(2, RoundingMode.HALF_UP));
        raw.put("orderCount", orderCount);
        raw.put("userCount", userCount);
        raw.put("repeatUserCount", repeatUserCount);
        raw.put("repeatRate", BigDecimal.valueOf(userCount == 0 ? 0 : repeatUserCount * 100.0 / userCount).setScale(1, RoundingMode.HALF_UP));
        raw.put("salesQty", salesQty);
        raw.put("totalStock", totalStock);
        raw.put("returnCount", returnCount);
        raw.put("returnRate", BigDecimal.valueOf(returnRatePct).setScale(1, RoundingMode.HALF_UP));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("dimensions", dimensions);
        result.put("raw", raw);
        return result;
    }

    /**
     * 导出周期统计报表为 Excel
     *
     * <p>Sheet1 每日销售统计 / Sheet2 图书销量榜 / Sheet3 订单明细流水
     * （明细含：创建时间/订单编号/商品名称/数量/单价/明细金额(数量×单价)/
     * 订单总额/用户姓名/联系电话/收货地址/实际支付金额，金额为数值单元格可直接计算）。</p>
     *
     * @param start    开始日期（含）
     * @param end      结束日期（不含）
     * @param response HTTP 响应
     */
    @Override
    public void exportExcel(String start, String end, HttpServletResponse response) {
        checkRange(start, end);
        try (Workbook workbook = new XSSFWorkbook()) {
            // 样式：表头 / 金额数值（#,##0.00）/ 时间文本
            CellStyle moneyStyle = workbook.createCellStyle();
            moneyStyle.setDataFormat(workbook.createDataFormat().getFormat("#,##0.00"));
            // Sheet1：每日销售统计
            List<Map<String, Object>> daily = dailyStats(start, end);
            Sheet dailySheet = workbook.createSheet("每日销售统计");
            writeHeader(dailySheet, new String[]{"日期", "订单总量", "实际销售金额(元)", "已完成订单数", "退货退款订单数"});
            int rowIdx = 1;
            for (Map<String, Object> row : daily) {
                Row r = dailySheet.createRow(rowIdx++);
                cell(r, 0, String.valueOf(row.get("statDate")));
                cell(r, 1, String.valueOf(row.get("orderCount")));
                numberCell(r, 2, toDouble(row.get("salesAmount")), moneyStyle);
                cell(r, 3, String.valueOf(row.get("completedCount")));
                cell(r, 4, String.valueOf(row.get("returnCount")));
            }
            // Sheet2：图书销量榜（最高 + 最低合并展示）
            Map<String, Object> rank = salesRank(start, end, 10);
            Sheet rankSheet = workbook.createSheet("图书销量榜");
            writeHeader(rankSheet, new String[]{"排名类型", "书名", "ISBN", "销售数量", "销售金额(元)"});
            rowIdx = 1;
            rowIdx = writeRankRows(rankSheet, rowIdx, "销量最高", (List<Map<String, Object>>) rank.get("top"), moneyStyle);
            writeRankRows(rankSheet, rowIdx, "销量最低", (List<Map<String, Object>>) rank.get("bottom"), moneyStyle);
            // Sheet3：订单明细流水（完整明细字段，一行一个商品明细）
            List<Map<String, Object>> details = statsMapper.orderDetailRows(start + " 00:00:00", end + " 00:00:00");
            details.replaceAll(this::normalize);
            Sheet detailSheet = workbook.createSheet("订单明细");
            writeHeader(detailSheet, new String[]{"订单创建时间", "订单编号", "商品名称", "商品数量", "商品单价(元)",
                    "明细金额(元)", "订单总额(元)", "用户姓名", "用户联系电话", "用户收货地址", "实际支付金额(元)", "订单状态"});
            rowIdx = 1;
            for (Map<String, Object> row : details) {
                Row r = detailSheet.createRow(rowIdx++);
                cell(r, 0, fmtDateTime(row.get("createTime")));
                cell(r, 1, String.valueOf(row.get("orderNo")));
                cell(r, 2, String.valueOf(row.get("goodsName")));
                numberCell(r, 3, toDouble(row.get("quantity")), null);
                numberCell(r, 4, toDouble(row.get("price")), moneyStyle);
                // 明细金额 = 商品数量 × 商品单价（计算口径保证准确）
                numberCell(r, 5, toDouble(row.get("quantity")) * toDouble(row.get("price")), moneyStyle);
                numberCell(r, 6, toDouble(row.get("orderAmount")), moneyStyle);
                cell(r, 7, String.valueOf(row.get("userName")));
                cell(r, 8, String.valueOf(row.get("receiverPhone")));
                cell(r, 9, String.valueOf(row.get("receiverAddress")));
                numberCell(r, 10, toDouble(row.get("paidAmount")), moneyStyle);
                cell(r, 11, orderStatusName(String.valueOf(row.get("orderStatus"))));
            }
            // 列宽自适应
            for (int i = 0; i < 5; i++) {
                dailySheet.autoSizeColumn(i);
                rankSheet.autoSizeColumn(i);
            }
            for (int i = 0; i < 12; i++) {
                detailSheet.autoSizeColumn(i);
            }
            // 输出下载流
            String fileName = URLEncoder.encode("销售统计报表_" + start + "_" + end + ".xlsx", StandardCharsets.UTF_8);
            response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''" + fileName);
            workbook.write(response.getOutputStream());
            log.info("统计报表已导出：{} ~ {}，日统计 {} 行 / 订单明细 {} 行", start, end, daily.size(), details.size());
        } catch (IOException e) {
            throw new BizException(500, "报表导出失败，请重试");
        }
    }

    /* ==================== 用户维度购买明细（按用户拆分导出） ==================== */

    /**
     * 用户维度购买分组列表
     *
     * @param start 开始日期（含）
     * @param end   结束日期（不含）
     * @return 用户购买分组行
     */
    @Override
    public List<Map<String, Object>> purchaseUsers(String start, String end) {
        checkRange(start, end);
        List<Map<String, Object>> rows = statsMapper.purchaseUserList(start + " 00:00:00", end + " 00:00:00");
        rows.replaceAll(this::normalize);
        return rows;
    }

    /**
     * 单个用户的图书购买明细（金额精确到分）
     *
     * @param userId 用户ID
     * @param start  开始日期（含）
     * @param end    结束日期（不含）
     * @return 该用户购买明细行
     */
    @Override
    public List<Map<String, Object>> userPurchases(Long userId, String start, String end) {
        checkRange(start, end);
        List<Map<String, Object>> rows = statsMapper.userPurchaseRows(userId, start + " 00:00:00", end + " 00:00:00");
        rows.replaceAll(this::normalize);
        // 金额精确到分（单价/小计统一 HALF_UP 到分，与系统原始数据一致）
        for (Map<String, Object> row : rows) {
            row.put("price", money2(toDouble(row.get("price"))));
            row.put("itemAmount", money2(toDouble(row.get("quantity")) * toDouble(row.get("price"))));
        }
        return rows;
    }

    /**
     * 按单个用户维度导出独立 Excel 明细表
     *
     * @param userId   用户ID
     * @param start    开始日期（含）
     * @param end      结束日期（不含）
     * @param response HTTP 响应
     */
    @Override
    public void exportUserExcel(Long userId, String start, String end, HttpServletResponse response) {
        List<Map<String, Object>> rows = userPurchases(userId, start, end);
        String userName = rows.isEmpty() ? String.valueOf(userId) : String.valueOf(rows.get(0).get("userName"));
        try (Workbook workbook = buildUserWorkbook(rows, userName)) {
            String fileName = URLEncoder.encode("用户购买明细_" + userName + "_" + start + "_" + end + ".xlsx",
                    StandardCharsets.UTF_8);
            response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''" + fileName);
            workbook.write(response.getOutputStream());
            log.info("用户购买明细已导出：userId={}, 用户={}, {} 行", userId, userName, rows.size());
        } catch (IOException e) {
            throw new BizException(500, "用户明细导出失败，请重试");
        }
    }

    /**
     * 全量用户明细导出：ZIP 拆分打包（每位用户一份独立 Excel，不同用户不合并）
     *
     * @param start    开始日期（含）
     * @param end      结束日期（不含）
     * @param response HTTP 响应（ZIP 下载流）
     */
    @Override
    public void exportAllUsersZip(String start, String end, HttpServletResponse response) {
        List<Map<String, Object>> users = purchaseUsers(start, end);
        String zipName = URLEncoder.encode("用户购买明细汇总_" + start + "_" + end + ".zip", StandardCharsets.UTF_8);
        response.setContentType("application/zip");
        response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''" + zipName);
        try (java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(response.getOutputStream())) {
            int index = 0;
            for (Map<String, Object> user : users) {
                Long userId = Long.valueOf(String.valueOf(user.get("userId")));
                String userName = String.valueOf(user.get("userName"));
                List<Map<String, Object>> rows = userPurchases(userId, start, end);
                if (rows.isEmpty()) {
                    continue;
                }
                // 每位用户一个独立 xlsx（文件名含序号+用户ID，防重名）
                index++;
                String entryName = String.format("%02d_用户购买明细_%s_uid%s.xlsx", index, sanitize(userName), userId);
                java.util.zip.ZipEntry entry = new java.util.zip.ZipEntry(entryName);
                zip.putNextEntry(entry);
                try (Workbook workbook = buildUserWorkbook(rows, userName);
                     java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream()) {
                    workbook.write(bos);
                    zip.write(bos.toByteArray());
                }
                zip.closeEntry();
            }
            log.info("用户购买明细 ZIP 已导出：{} ~ {}，共 {} 位用户独立表格", start, end, index);
        } catch (IOException e) {
            throw new BizException(500, "用户明细汇总导出失败，请重试");
        }
    }

    /**
     * 构建单个用户的购买明细工作簿（清晰表头 + 列宽适配 + 金额精确到分）
     *
     * @param rows     用户明细行
     * @param userName 用户姓名（Sheet 命名）
     * @return 工作簿
     */
    private Workbook buildUserWorkbook(List<Map<String, Object>> rows, String userName) {
        Workbook workbook = new XSSFWorkbook();
        CellStyle moneyStyle = workbook.createCellStyle();
        moneyStyle.setDataFormat(workbook.createDataFormat().getFormat("#,##0.00"));
        Sheet sheet = workbook.createSheet(sanitize(userName).length() > 28
                ? sanitize(userName).substring(0, 28) : sanitize(userName));
        writeHeader(sheet, new String[]{"订单创建时间", "订单号", "图书名称", "图书单价(元)", "购买数量",
                "小计(元)=单价×数量", "用户姓名", "用户联系电话", "用户收货地址"});
        int rowIdx = 1;
        for (Map<String, Object> row : rows) {
            Row r = sheet.createRow(rowIdx++);
            cell(r, 0, fmtDateTime(row.get("createTime")));
            cell(r, 1, String.valueOf(row.get("orderNo")));
            cell(r, 2, String.valueOf(row.get("goodsName")));
            numberCell(r, 3, money2(toDouble(row.get("price"))), moneyStyle);
            numberCell(r, 4, toDouble(row.get("quantity")), null);
            // 小计 = 单价 × 数量（精确到分）
            numberCell(r, 5, money2(toDouble(row.get("quantity")) * toDouble(row.get("price"))), moneyStyle);
            cell(r, 6, String.valueOf(row.get("userName")));
            cell(r, 7, String.valueOf(row.get("userPhone")));
            cell(r, 8, String.valueOf(row.get("userAddress")));
        }
        for (int i = 0; i < 9; i++) {
            sheet.autoSizeColumn(i);
        }
        return workbook;
    }

    /**
     * 金额精确到分（HALF_UP，与系统存储金额口径一致）
     *
     * @param value 原始金额
     * @return 精确到分的金额
     */
    private double money2(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    /**
     * 文件名/Sheet 名净化（去除文件系统非法字符）
     *
     * @param name 原始名称
     * @return 净化后名称
     */
    private String sanitize(String name) {
        return name == null ? "未知用户" : name.replaceAll("[\\\\/:*?\"<>|]", "_");
    }

    /* ==================== 私有辅助方法 ==================== */

    /**
     * 聚合行列名归一化（统一输出驼峰，兜底 H2/MySQL 列名大小写差异）
     *
     * @param row 原始聚合行
     * @return 驼峰键名行
     */
    private Map<String, Object> normalize(Map<String, Object> row) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (row != null) {
            row.forEach((k, v) -> out.put(COLUMN_ALIASES.getOrDefault(String.valueOf(k).toLowerCase(), k), v));
        }
        return out;
    }

    /**
     * 写销量榜行
     *
     * @param sheet       目标 Sheet
     * @param rowIdx      起始行号
     * @param label       排名类型（销量最高/最低）
     * @param rows        榜单行
     * @param moneyStyle  金额数值格式
     * @return 下一行号
     */
    private int writeRankRows(Sheet sheet, int rowIdx, String label, List<Map<String, Object>> rows, CellStyle moneyStyle) {
        for (Map<String, Object> row : rows) {
            Row r = sheet.createRow(rowIdx++);
            cell(r, 0, label);
            cell(r, 1, String.valueOf(row.get("name")));
            cell(r, 2, String.valueOf(row.get("isbn") == null ? "-" : row.get("isbn")));
            cell(r, 3, String.valueOf(row.get("saleCount")));
            numberCell(r, 4, toDouble(row.get("saleAmount")), moneyStyle);
        }
        return rowIdx;
    }

    /**
     * 写表头（带背景色样式）
     *
     * @param sheet   目标 Sheet
     * @param headers 表头文本
     */
    private void writeHeader(Sheet sheet, String[] headers) {
        Row row = sheet.createRow(0);
        CellStyle style = sheet.getWorkbook().createCellStyle();
        Font font = sheet.getWorkbook().createFont();
        font.setBold(true);
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        for (int i = 0; i < headers.length; i++) {
            Cell cell = row.createCell(i);
            cell.setCellValue(headers[i]);
            cell.setCellStyle(style);
        }
    }

    /**
     * 写单元格文本
     *
     * @param row    行对象
     * @param idx    列号
     * @param value  文本值
     */
    private void cell(Row row, int idx, String value) {
        row.createCell(idx).setCellValue(value);
    }

    /**
     * 写数值单元格（金额/数量列专用：数值类型可直接参与计算，style 可空）
     *
     * @param row   行对象
     * @param idx   列号
     * @param value 数值
     * @param style 格式样式（可空）
     */
    private void numberCell(Row row, int idx, double value, CellStyle style) {
        Cell cell = row.createCell(idx);
        cell.setCellValue(value);
        if (style != null) {
            cell.setCellStyle(style);
        }
    }

    /**
     * 时间值格式化为 yyyy-MM-dd HH:mm:ss（兼容 LocalDateTime / Timestamp / String）
     *
     * @param value 时间值
     * @return 格式化时间文本
     */
    private String fmtDateTime(Object value) {
        if (value == null) {
            return "-";
        }
        if (value instanceof java.time.LocalDateTime ldt) {
            return ldt.format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        }
        String text = String.valueOf(value);
        return text.replace('T', ' ').length() > 19 ? text.replace('T', ' ').substring(0, 19) : text.replace('T', ' ');
    }

    /**
     * 订单状态中文名（导出报表展示）
     *
     * @param status 状态码
     * @return 中文名
     */
    private String orderStatusName(String status) {
        return switch (status) {
            case "SUBMITTED" -> "待支付";
            case "PAID" -> "已支付";
            case "COMPLETED" -> "已完成";
            case "RETURNED" -> "已退货退款";
            default -> status;
        };
    }

    /**
     * 构造雷达维度项
     *
     * @param name    维度名
     * @param value   归一化分值（0~100，仅用于图形半径）
     * @param display 真实业务值展示文本（标签显示，保证指标口径与统计卡一致）
     * @return 维度 Map
     */
    private Map<String, Object> dim(String name, double value, String display) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("name", name);
        map.put("value", BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP));
        map.put("display", display);
        return map;
    }

    /**
     * 归一化得分（值/基准*100，钳制 0~100）
     *
     * @param value 实际值
     * @param base  满分基准
     * @return 0~100 分值
     */
    private double score(double value, double base) {
        if (base <= 0) {
            return 0;
        }
        return clamp(value / base * 100);
    }

    /**
     * 钳制分值到 0~100
     *
     * @param v 原始分值
     * @return 钳制后分值
     */
    private double clamp(double v) {
        return Math.max(0, Math.min(100, v));
    }

    /**
     * 日期区间校验
     *
     * @param start 开始日期
     * @param end   结束日期
     */
    private void checkRange(String start, String end) {
        if (start == null || end == null || start.isBlank() || end.isBlank()) {
            throw new BizException(400, "请指定统计日期区间");
        }
        if (start.compareTo(end) > 0) {
            throw new BizException(400, "开始日期不能晚于结束日期");
        }
    }

    /**
     * Object 安全转 double
     *
     * @param value 原始值
     * @return double 值
     */
    private double toDouble(Object value) {
        return value == null ? 0 : new BigDecimal(String.valueOf(value)).doubleValue();
    }

    /**
     * Object 安全转 long
     *
     * @param value 原始值
     * @return long 值
     */
    private long toLong(Object value) {
        return value == null ? 0 : new BigDecimal(String.valueOf(value)).longValue();
    }
}
