package com.bookmarket.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * 流水统计 Mapper（DAO 层）
 *
 * <p>统计口径说明（误差率 0 保障：全部从订单/退货流水表实时聚合，无缓存无估算）：</p>
 * <ul>
 *   <li>销售金额 = 已支付订单（PAID/COMPLETED）金额，退货订单（RETURNED）实时剔除；</li>
 *   <li>销量 = 订单明细数量，退货订单明细实时剔除（净销量）；</li>
 *   <li>退货订单数 = 已退款（REFUNDED）退货单对应订单数。</li>
 * </ul>
 *
 * @author book-market
 */
@Mapper
public interface StatsMapper {

    /**
     * 按自然日统计销售数据
     *
     * <p>返回列：statDate(日期) / orderCount(订单总量) / salesAmount(实际销售金额)
     * / completedCount(已完成订单数) / returnCount(退货退款订单数)</p>
     *
     * @param start 开始时间（含）
     * @param end   结束时间（不含）
     * @return 按日统计行
     */
    @Select("SELECT DATE(o.create_time) AS statDate, " +
            "COUNT(*) AS orderCount, " +
            "COALESCE(SUM(CASE WHEN o.status IN ('PAID','COMPLETED') THEN o.total_amount ELSE 0 END), 0) AS salesAmount, " +
            "SUM(CASE WHEN o.status = 'COMPLETED' THEN 1 ELSE 0 END) AS completedCount, " +
            "SUM(CASE WHEN o.status = 'RETURNED' THEN 1 ELSE 0 END) AS returnCount " +
            "FROM order_info o " +
            "WHERE o.create_time >= #{start} AND o.create_time < #{end} " +
            "GROUP BY DATE(o.create_time) ORDER BY statDate")
    List<Map<String, Object>> dailyStats(@Param("start") String start, @Param("end") String end);

    /**
     * 周期图书销量榜（净销量：已支付订单明细剔除退货订单）
     *
     * <p>返回列：name(书名) / isbn / saleCount(净销量) / saleAmount(净销售额)</p>
     *
     * @param start 开始时间（含）
     * @param end   结束时间（不含）
     * @param limit 返回条数
     * @param asc   true=升序（销量最低） / false=降序（销量最高）
     * @return 图书销量行
     */
    @Select("<script>SELECT g.name AS name, g.isbn AS isbn, " +
            "COALESCE(SUM(oi.count), 0) AS saleCount, " +
            "COALESCE(SUM(oi.price * oi.count), 0) AS saleAmount " +
            "FROM order_item oi " +
            "JOIN order_info o ON o.id = oi.order_id " +
            "JOIN book_goods g ON g.id = oi.goods_id " +
            "WHERE o.status IN ('PAID','COMPLETED') AND o.create_time &gt;= #{start} AND o.create_time &lt; #{end} " +
            "GROUP BY g.id, g.name, g.isbn " +
            "ORDER BY saleCount <choose><when test='asc'>ASC</when><otherwise>DESC</otherwise></choose>, g.id DESC " +
            "LIMIT #{limit}</script>")
    List<Map<String, Object>> bookSalesRank(@Param("start") String start, @Param("end") String end,
                                            @Param("limit") int limit, @Param("asc") boolean asc);

    /**
     * 雷达图基础指标：销售金额 / 订单量 / 退货订单数
     *
     * @param start 开始时间（含）
     * @param end   结束时间（不含）
     * @return 指标行（salesAmount / orderCount / returnCount）
     */
    @Select("SELECT COALESCE(SUM(CASE WHEN status IN ('PAID','COMPLETED') THEN total_amount ELSE 0 END), 0) AS salesAmount, " +
            "COUNT(*) AS orderCount, " +
            "SUM(CASE WHEN status = 'RETURNED' THEN 1 ELSE 0 END) AS returnCount " +
            "FROM order_info WHERE create_time >= #{start} AND create_time < #{end}")
    Map<String, Object> radarOrderMetrics(@Param("start") String start, @Param("end") String end);

    /**
     * 复购指标：下单用户总数与复购用户数（≥2 单）
     *
     * @param start 开始时间（含）
     * @param end   结束时间（不含）
     * @return 指标行（userCount / repeatUserCount）
     */
    @Select("SELECT COUNT(*) AS userCount, COALESCE(SUM(CASE WHEN cnt >= 2 THEN 1 ELSE 0 END), 0) AS repeatUserCount " +
            "FROM (SELECT user_id, COUNT(*) AS cnt FROM order_info " +
            "WHERE create_time >= #{start} AND create_time < #{end} GROUP BY user_id) t")
    Map<String, Object> radarUserMetrics(@Param("start") String start, @Param("end") String end);

    /**
     * 周期净销量（库存周转效率分子）
     *
     * @param start 开始时间（含）
     * @param end   结束时间（不含）
     * @return 净销量
     */
    @Select("SELECT COALESCE(SUM(oi.count), 0) FROM order_item oi " +
            "JOIN order_info o ON o.id = oi.order_id " +
            "WHERE o.status IN ('PAID','COMPLETED') AND o.create_time >= #{start} AND o.create_time < #{end}")
    long periodSalesQty(@Param("start") String start, @Param("end") String end);

    /**
     * 当前在售总库存（库存周转效率分母）
     *
     * @return 总库存
     */
    @Select("SELECT COALESCE(SUM(stock), 0) FROM book_goods WHERE is_deleted = 0 AND status = 1")
    long totalStock();

    /**
     * 订单明细流水行（Excel 导出：完整明细字段）
     *
     * <p>返回列：createTime(创建时间) / orderNo(订单编号) / goodsName(商品名称)
     * / quantity(数量) / price(单价) / itemAmount(明细金额=数量×单价)
     * / orderAmount(订单总额) / userName(用户姓名) / receiverPhone(联系电话)
     * / receiverAddress(收货地址) / paidAmount(实际支付金额) / orderStatus(订单状态)</p>
     *
     * @param start 开始时间（含）
     * @param end   结束时间（不含）
     * @return 订单明细行（一行一个商品明细）
     */
    @Select("SELECT o.create_time AS createTime, " +
            "o.order_no AS orderNo, " +
            "oi.goods_name AS goodsName, " +
            "oi.count AS quantity, " +
            "oi.price AS price, " +
            "(oi.count * oi.price) AS itemAmount, " +
            "o.total_amount AS orderAmount, " +
            "o.receiver_name AS userName, " +
            "o.receiver_phone AS receiverPhone, " +
            "o.receiver_address AS receiverAddress, " +
            "COALESCE(p.amount, 0) AS paidAmount, " +
            "o.status AS orderStatus " +
            "FROM order_item oi " +
            "JOIN order_info o ON o.id = oi.order_id " +
            "LEFT JOIN pay_order p ON p.order_id = o.id " +
            "WHERE o.create_time >= #{start} AND o.create_time < #{end} " +
            "ORDER BY o.create_time DESC, o.id DESC, oi.id")
    List<Map<String, Object>> orderDetailRows(@Param("start") String start, @Param("end") String end);

    /**
     * 用户维度购买分组列表（按用户账号聚合：姓名/电话/地址/订单数/消费总额）
     *
     * <p>返回列：userId / userName / userPhone / userAddress / orderCount / totalAmount。
     * 一位用户一行（收货信息取该用户订单中的主要信息，明细行内保留每单准确收货信息）。</p>
     *
     * @param start 开始时间（含）
     * @param end   结束时间（不含）
     * @return 用户购买分组行
     */
    @Select("SELECT o.user_id AS userId, " +
            "MAX(o.receiver_name) AS userName, " +
            "MAX(o.receiver_phone) AS userPhone, " +
            "MAX(o.receiver_address) AS userAddress, " +
            "COUNT(DISTINCT o.id) AS orderCount, " +
            "COALESCE(SUM(o.total_amount), 0) AS totalAmount " +
            "FROM order_info o " +
            "WHERE o.create_time >= #{start} AND o.create_time < #{end} " +
            "GROUP BY o.user_id " +
            "ORDER BY totalAmount DESC")
    List<Map<String, Object>> purchaseUserList(@Param("start") String start, @Param("end") String end);

    /**
     * 单个用户的图书购买明细行（导出与展开查询共用）
     *
     * <p>返回列：createTime / orderNo / goodsName / price(单价) / quantity(数量)
     * / itemAmount(小计=单价×数量) / userName / userPhone / userAddress</p>
     *
     * @param userId 用户ID
     * @param start  开始时间（含）
     * @param end    结束时间（不含）
     * @return 该用户购买明细行（一行一书）
     */
    @Select("SELECT o.create_time AS createTime, " +
            "o.order_no AS orderNo, " +
            "oi.goods_name AS goodsName, " +
            "oi.price AS price, " +
            "oi.count AS quantity, " +
            "(oi.count * oi.price) AS itemAmount, " +
            "o.receiver_name AS userName, " +
            "o.receiver_phone AS userPhone, " +
            "o.receiver_address AS userAddress " +
            "FROM order_item oi " +
            "JOIN order_info o ON o.id = oi.order_id " +
            "WHERE o.user_id = #{userId} AND o.create_time >= #{start} AND o.create_time < #{end} " +
            "ORDER BY o.create_time DESC, o.id DESC, oi.id")
    List<Map<String, Object>> userPurchaseRows(@Param("userId") Long userId,
                                               @Param("start") String start, @Param("end") String end);
}
