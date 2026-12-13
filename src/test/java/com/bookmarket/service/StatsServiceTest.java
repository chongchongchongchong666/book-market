package com.bookmarket.service;

import com.bookmarket.dto.GoodsForm;
import com.bookmarket.entity.OrderInfo;
import com.bookmarket.entity.OrderItem;
import com.bookmarket.entity.PayOrder;
import com.bookmarket.entity.ReturnOrder;
import com.bookmarket.entity.User;
import com.bookmarket.mapper.BookGoodsMapper;
import com.bookmarket.mapper.OrderInfoMapper;
import com.bookmarket.mapper.OrderItemMapper;
import com.bookmarket.mapper.PayOrderMapper;
import com.bookmarket.mapper.UserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 流水统计模块单元测试
 *
 * <p>覆盖场景：按日统计口径（订单量/净销售额/完成数/退货数）、
 * 销量最高最低书籍（含 ISBN）、雷达五维度、Excel 导出。
 * 误差率 0 验证：统计数据与退货退款实时联动。</p>
 *
 * @author book-market
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("流水统计模块测试")
class StatsServiceTest {

    @Autowired
    private StatsService statsService;

    @Autowired
    private ReturnService returnService;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private OrderInfoMapper orderMapper;

    @Autowired
    private OrderItemMapper orderItemMapper;

    @Autowired
    private PayOrderMapper payOrderMapper;

    @Autowired
    private BookGoodsMapper goodsMapper;

    @Autowired
    private GoodsService goodsService;

    /** 测试用户 */
    private User buyer;

    /** 流水管理员 */
    private User finance;

    /** 今日日期（yyyy-MM-dd） */
    private String today;

    /**
     * 每个测试前准备：用户 + 今日日期
     */
    @BeforeEach
    void setUp() {
        buyer = createUser("stat_buyer", "USER");
        finance = createUser("stat_finance", "FINANCE");
        today = java.time.LocalDate.now().toString();
    }

    /**
     * 按日统计口径：订单总量/实际销售金额（退货剔除）/已完成/退货数
     * （共享测试库存在其他用例订单，采用增量快照断言，口径误差率 0）
     */
    @Test
    @DisplayName("日统计：订单/金额/完成/退货口径准确（误差率 0）")
    void testDailyStats() {
        Long bookA = createGoods("统计书A", "978-7-0001");
        // 操作前快照（共享库中有其他用例造的订单，按增量断言）
        Map<String, Object> before = todayRow();
        long orderBefore = toLong(before.get("orderCount"));
        double salesBefore = toDouble(before.get("salesAmount"));
        long completedBefore = toLong(before.get("completedCount"));
        long returnBefore = toLong(before.get("returnCount"));
        // 2 笔已支付订单（一笔随后退货）+ 1 笔已完成订单
        OrderInfo o1 = createOrder(bookA, "PAID", 1, "20.00");
        createOrder(bookA, "PAID", 1, "30.00");
        createOrder(bookA, "COMPLETED", 2, "40.00");
        // 退货退款 o1（20 元）
        ReturnOrder ret = returnService.apply(o1.getId(), "质量问题，申请退货退款", null, buyer);
        returnService.audit(ret.getId(), true, "通过", finance);

        Map<String, Object> row = todayRow();
        assertEquals(orderBefore + 3, toLong(row.get("orderCount")), "订单总量增量=3");
        assertEquals(salesBefore + 70.0, toDouble(row.get("salesAmount")), 0.01,
                "实际销售金额增量=20+30+40-20退货=70");
        assertEquals(completedBefore + 1, toLong(row.get("completedCount")), "已完成订单数增量=1");
        assertEquals(returnBefore + 1, toLong(row.get("returnCount")), "退货退款订单数增量=1");
    }

    /**
     * 销量最高/最低书籍（含 ISBN、销售数量、销售金额）
     */
    @Test
    @DisplayName("销量榜：最高/最低书籍含 ISBN 与销售数据")
    void testSalesRank() {
        Long hot = createGoods("热门书", "978-7-0002");
        Long cold = createGoods("冷门书", "978-7-0003");
        createOrder(hot, "PAID", 3, "60.00");
        createOrder(cold, "PAID", 1, "10.00");

        Map<String, Object> rank = statsService.salesRank(today, plusDay(today), 5);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> top = (List<Map<String, Object>>) rank.get("top");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> bottom = (List<Map<String, Object>>) rank.get("bottom");
        // 最高：热门书 3 本；最低：冷门书 1 本
        assertEquals("热门书", top.get(0).get("name"));
        assertEquals("978-7-0002", top.get(0).get("isbn"), "榜单应展示 ISBN");
        assertEquals(3L, toLong(top.get(0).get("saleCount")));
        assertEquals(60.0, toDouble(top.get(0).get("saleAmount")), 0.01);
        assertEquals("冷门书", bottom.get(0).get("name"));
        assertEquals(1L, toLong(bottom.get(0).get("saleCount")));
    }

    /**
     * 雷达图五维度：分值 0~100 且维度齐全（增量断言订单量）
     */
    @Test
    @DisplayName("雷达图：五维度分值合法")
    void testRadar() {
        Long book = createGoods("雷达书", "978-7-0004");
        long orderBefore = toLong(((Map<String, Object>) statsService.radar(today, plusDay(today)).get("raw")).get("orderCount"));
        createOrder(book, "PAID", 2, "40.00");

        Map<String, Object> radar = statsService.radar(today, plusDay(today));

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> dims = (List<Map<String, Object>>) radar.get("dimensions");
        assertEquals(5, dims.size(), "应有五个维度");
        String[] expected = {"销售金额", "订单量", "用户复购率", "库存周转效率", "退货率"};
        for (int i = 0; i < 5; i++) {
            assertEquals(expected[i], dims.get(i).get("name"));
            double value = toDouble(dims.get(i).get("value"));
            assertTrue(value >= 0 && value <= 100, "维度分值应在 0~100：" + value);
        }
        Map<String, Object> raw = (Map<String, Object>) radar.get("raw");
        assertEquals(orderBefore + 1, toLong(raw.get("orderCount")), "订单量增量=1");
    }

    /**
     * Excel 导出：生成有效 xlsx（三 Sheet）+ 订单明细字段完整、明细金额=数量×单价
     */
    @Test
    @DisplayName("导出：Excel 报表含订单明细完整字段")
    void testExportExcel() throws Exception {
        Long book = createGoods("导出书", "978-7-0005");
        createOrder(book, "PAID", 2, "25.00");
        MockHttpServletResponse response = new MockHttpServletResponse();

        statsService.exportExcel(today, plusDay(today), response);

        byte[] content = response.getContentAsByteArray();
        assertTrue(content.length > 500, "Excel 文件应有有效内容");
        // xlsx 魔数 PK
        assertEquals('P', content[0]);
        assertEquals('K', content[1]);
        assertTrue(response.getHeader("Content-Disposition").contains("attachment"), "应为下载响应");
        // 读回验证：三 Sheet + 订单明细完整字段 + 明细金额计算准确
        try (org.apache.poi.ss.usermodel.Workbook wb =
                     new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(content))) {
            assertTrue(wb.getNumberOfSheets() >= 3, "应有三个 Sheet");
            org.apache.poi.ss.usermodel.Sheet detail = wb.getSheet("订单明细");
            assertNotNull(detail, "订单明细 Sheet 应存在");
            // 表头完整（需求字段逐项核对）
            org.apache.poi.ss.usermodel.Row header = detail.getRow(0);
            assertEquals("订单创建时间", header.getCell(0).getStringCellValue());
            assertEquals("订单编号", header.getCell(1).getStringCellValue());
            assertEquals("商品名称", header.getCell(2).getStringCellValue());
            assertEquals("商品数量", header.getCell(3).getStringCellValue());
            assertEquals("商品单价(元)", header.getCell(4).getStringCellValue());
            assertEquals("明细金额(元)", header.getCell(5).getStringCellValue());
            assertEquals("订单总额(元)", header.getCell(6).getStringCellValue());
            assertEquals("用户姓名", header.getCell(7).getStringCellValue());
            assertEquals("用户联系电话", header.getCell(8).getStringCellValue());
            assertEquals("用户收货地址", header.getCell(9).getStringCellValue());
            assertEquals("实际支付金额(元)", header.getCell(10).getStringCellValue());
            // 明细数据行：数值自洽验证（数量×单价=明细金额，数值单元格可计算）
            org.apache.poi.ss.usermodel.Row row = detail.getRow(1);
            assertNotNull(row, "应有订单明细数据行");
            double qty = row.getCell(3).getNumericCellValue();
            double price = row.getCell(4).getNumericCellValue();
            double itemAmount = row.getCell(5).getNumericCellValue();
            assertEquals(qty * price, itemAmount, 0.01, "明细金额=数量×单价");
            assertEquals("13800000000", row.getCell(8).getStringCellValue(), "联系电话应完整");
            assertTrue(row.getCell(0).getStringCellValue().length() >= 19, "创建时间应精确到秒");
            // 全部明细行计算自洽（数据准确无遗漏）
            for (int i = 1; i <= detail.getLastRowNum(); i++) {
                org.apache.poi.ss.usermodel.Row r = detail.getRow(i);
                if (r == null) continue;
                assertEquals(r.getCell(3).getNumericCellValue() * r.getCell(4).getNumericCellValue(),
                        r.getCell(5).getNumericCellValue(), 0.01, "第 " + i + " 行明细金额应=数量×单价");
            }
        }
    }

    /**
     * 用户购买明细：字段完整 + 小计=单价×数量精确到分
     */
    @Test
    @DisplayName("用户明细：字段完整且小计精确到分")
    void testUserPurchases() {
        Long book = createGoods("用户明细书", "978-7-0006");
        createOrder(book, "PAID", 3, "33.33");   // 单价 11.11 × 3 = 33.33

        List<Map<String, Object>> rows = statsService.userPurchases(buyer.getId(), today, plusDay(today));
        assertTrue(!rows.isEmpty(), "应有购买明细");
        Map<String, Object> row = rows.get(0);
        // 字段完整（需求逐项）
        assertNotNull(row.get("createTime"));
        assertNotNull(row.get("orderNo"));
        assertEquals("用户明细书", row.get("goodsName"));
        assertEquals(11.11, toDouble(row.get("price")), 0.001, "图书单价");
        assertEquals(3, toLong(row.get("quantity")), "购买数量");
        assertEquals(33.33, toDouble(row.get("itemAmount")), 0.001, "小计=单价×数量精确到分");
        assertEquals("测试收货人", row.get("userName"), "用户姓名与原始数据一致");
        assertEquals("13800000000", row.get("userPhone"), "联系电话与原始数据一致");
        assertEquals("测试地址", row.get("userAddress"), "收货地址与原始数据一致");
    }

    /**
     * 单用户独立导出：一位用户一份 Excel（Sheet 表头完整 + 金额到分）
     */
    @Test
    @DisplayName("导出：单用户独立 Excel 明细表")
    void testExportUserExcel() throws Exception {
        Long book = createGoods("独立导出书", "978-7-0007");
        createOrder(book, "PAID", 2, "20.00");   // 单价 10.00 × 2
        MockHttpServletResponse response = new MockHttpServletResponse();

        statsService.exportUserExcel(buyer.getId(), today, plusDay(today), response);

        byte[] content = response.getContentAsByteArray();
        assertTrue(content.length > 400, "用户明细文件应有有效内容");
        assertTrue(response.getHeader("Content-Disposition").contains("attachment"), "应为下载响应");
        try (org.apache.poi.ss.usermodel.Workbook wb =
                     new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(content))) {
            assertEquals(1, wb.getNumberOfSheets(), "单用户导出为独立单 Sheet 文件");
            org.apache.poi.ss.usermodel.Sheet sheet = wb.getSheetAt(0);
            org.apache.poi.ss.usermodel.Row header = sheet.getRow(0);
            assertEquals("订单创建时间", header.getCell(0).getStringCellValue());
            assertEquals("订单号", header.getCell(1).getStringCellValue());
            assertEquals("图书名称", header.getCell(2).getStringCellValue());
            assertEquals("图书单价(元)", header.getCell(3).getStringCellValue());
            assertEquals("购买数量", header.getCell(4).getStringCellValue());
            assertEquals("小计(元)=单价×数量", header.getCell(5).getStringCellValue());
            assertEquals("用户姓名", header.getCell(6).getStringCellValue());
            assertEquals("用户联系电话", header.getCell(7).getStringCellValue());
            assertEquals("用户收货地址", header.getCell(8).getStringCellValue());
            // 金额精确到分
            org.apache.poi.ss.usermodel.Row row = sheet.getRow(1);
            assertEquals(10.00, row.getCell(3).getNumericCellValue(), 0.001);
            assertEquals(20.00, row.getCell(5).getNumericCellValue(), 0.001, "小计=单价×数量精确到分");
        }
    }

    /**
     * 全量用户 ZIP 导出：每位用户一份独立 Excel（不同用户不合并到同一张表）
     */
    @Test
    @DisplayName("导出：ZIP 按用户拆分独立明细表")
    void testExportAllUsersZip() throws Exception {
        Long bookA = createGoods("ZIP书A", "978-7-0008");
        Long bookB = createGoods("ZIP书B", "978-7-0009");
        createOrder(bookA, "PAID", 1, "15.00");
        // 第二位用户（独立收货信息）
        buyer = createUser("zip_buyer2", "USER");
        createOrder(bookB, "PAID", 2, "30.00");
        MockHttpServletResponse response = new MockHttpServletResponse();

        statsService.exportAllUsersZip(today, plusDay(today), response);

        byte[] content = response.getContentAsByteArray();
        assertTrue(response.getHeader("Content-Disposition").contains(".zip"), "应为 ZIP 下载");
        // 解包验证：每位用户一个独立 xlsx 条目
        try (java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(content))) {
            int entries = 0;
            java.util.zip.ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                entries++;
                assertTrue(entry.getName().endsWith(".xlsx"), "每个条目应为独立 Excel 文件");
                assertTrue(entry.getName().contains("用户购买明细"), "文件名应标识用户明细");
            }
            assertTrue(entries >= 2, "两位用户应各有独立明细文件（不合并）");
        }
    }

    /* ==================== 测试辅助方法 ==================== */

    /**
     * 获取今日统计行快照（无数据时返回 0 值行）
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> todayRow() {
        List<Map<String, Object>> rows = statsService.dailyStats(today, plusDay(today));
        for (Map<String, Object> row : rows) {
            if (String.valueOf(row.get("statDate")).startsWith(today)) {
                return row;
            }
        }
        return java.util.Map.of("orderCount", 0L, "salesAmount", 0, "completedCount", 0L, "returnCount", 0L);
    }

    /**
     * 日期 +1 天（统计区间左闭右开）
     */
    private String plusDay(String date) {
        return java.time.LocalDate.parse(date).plusDays(1).toString();
    }

    /**
     * 创建测试用户
     */
    private User createUser(String username, String role) {
        User user = new User();
        user.setUsername(username + "_" + java.util.UUID.randomUUID().toString().substring(0, 8));
        user.setPassword("$2a$10$testtesttesttesttesttest");
        user.setNickname("统计测试用户");
        user.setRole(role);
        user.setStatus(1);
        userMapper.insert(user);
        return user;
    }

    /**
     * 创建测试商品（含 ISBN）
     */
    private Long createGoods(String name, String isbn) {
        GoodsForm form = new GoodsForm();
        form.setName(name);
        form.setAuthor("统计作者");
        form.setPublisher("统计出版社");
        form.setPrice(new BigDecimal("20.00"));
        form.setConditionGrade("NEW");
        form.setConditionDesc("全新统计测试书");
        form.setCoverImage("/img/covers/cover1.svg");
        form.setCategoryId(1L);
        form.setStock(50);
        form.setStatus(1);
        form.setIsbn(isbn);
        Long id = goodsService.create(form, buyer);
        return id;
    }

    /**
     * 创建测试订单（含明细 + 支付单，create_time 为当前时刻）
     */
    private OrderInfo createOrder(Long goodsId, String status, int count, String amount) {
        OrderInfo order = new OrderInfo();
        order.setOrderNo("ST" + System.currentTimeMillis() + (int) (Math.random() * 900 + 100));
        order.setUserId(buyer.getId());
        order.setTotalAmount(new BigDecimal(amount));
        order.setStatus(status);
        order.setReceiverName("测试收货人");
        order.setReceiverPhone("13800000000");
        order.setReceiverAddress("测试地址");
        orderMapper.insert(order);
        OrderItem item = new OrderItem();
        item.setOrderId(order.getId());
        item.setGoodsId(goodsId);
        item.setGoodsName(goodsMapper.selectById(goodsId).getName());
        item.setCoverImage("/img/covers/cover1.svg");
        item.setPrice(new BigDecimal(amount).divide(BigDecimal.valueOf(count)));
        item.setCount(count);
        orderItemMapper.batchInsert(List.of(item));
        PayOrder pay = new PayOrder();
        pay.setPayNo("SP" + System.currentTimeMillis() + (int) (Math.random() * 900 + 100));
        pay.setOrderId(order.getId());
        pay.setOrderNo(order.getOrderNo());
        pay.setAmount(new BigDecimal(amount));
        pay.setPayType("WECHAT");
        pay.setPayStatus("PAID");
        pay.setNotifyCount(0);
        payOrderMapper.insert(pay);
        return order;
    }

    /**
     * Object 安全转 long
     */
    private long toLong(Object value) {
        return value == null ? 0 : new BigDecimal(String.valueOf(value)).longValue();
    }

    /**
     * Object 安全转 double
     */
    private double toDouble(Object value) {
        return value == null ? 0 : new BigDecimal(String.valueOf(value)).doubleValue();
    }
}
