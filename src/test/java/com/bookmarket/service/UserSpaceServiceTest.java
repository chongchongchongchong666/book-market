package com.bookmarket.service;

import com.bookmarket.dto.GoodsForm;
import com.bookmarket.entity.FeedbackOperateLog;
import com.bookmarket.entity.SearchHistory;
import com.bookmarket.entity.User;
import com.bookmarket.entity.UserAddress;
import com.bookmarket.entity.UserFeedback;
import com.bookmarket.entity.UserMessage;
import com.bookmarket.exception.BizException;
import com.bookmarket.mapper.UserMapper;
import com.bookmarket.util.PageResult;
import com.bookmarket.vo.BrowseHistoryVO;
import com.bookmarket.vo.FavoriteVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 个人用户端服务测试（地址簿 / 收藏夹 / 浏览与搜索历史 / 站内消息 / 意见反馈）
 *
 * <p>覆盖场景：地址增删改查与默认地址唯一性、收藏切换与分页快照、
 * 浏览与搜索足迹的幂等记录与裁剪、消息发送/已读/未读计数、
 * 反馈提交校验与列表、全链路数据隔离（越权按不存在处理）。</p>
 *
 * @author book-market
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("个人用户端服务测试（地址/收藏/历史/消息/反馈）")
class UserSpaceServiceTest {

    @Autowired
    private AddressService addressService;

    @Autowired
    private FavoriteService favoriteService;

    @Autowired
    private HistoryService historyService;

    @Autowired
    private MessageService messageService;

    @Autowired
    private FeedbackService feedbackService;

    @Autowired
    private GoodsService goodsService;

    @Autowired
    private UserMapper userMapper;

    /** 测试用户 */
    private User user;

    /** 另一测试用户（数据隔离校验用） */
    private User other;

    /** 测试商品ID */
    private Long goodsId;

    /**
     * 每个测试前准备：两个用户 + 一件商品
     */
    @BeforeEach
    void setUp() {
        user = createUser("space_a");
        other = createUser("space_b");
        goodsId = createGoods("个人中心测试用书");
    }

    /* ==================== 收货地址簿 ==================== */

    /**
     * 地址新增：字段完整落库，首条自动成为默认地址
     */
    @Test
    @DisplayName("地址：新增后首条自动默认")
    void testAddressAddFirstDefault() {
        UserAddress saved = addressService.save(user.getId(), buildAddress("张三", "13800000001", "学校宿舍 3 栋 402", null));

        assertNotNull(saved.getId(), "新增后应返回地址ID");
        assertEquals(1, saved.getIsDefault(), "首条地址应自动成为默认");
    }

    /**
     * 默认地址唯一：设置新默认后旧默认自动取消
     */
    @Test
    @DisplayName("地址：默认地址唯一")
    void testAddressDefaultUnique() {
        UserAddress first = addressService.save(user.getId(), buildAddress("张三", "13800000001", "学校宿舍 3 栋 402", 1));
        UserAddress second = addressService.save(user.getId(), buildAddress("李四", "13800000002", "家属院 5 单元 101", 1));

        List<UserAddress> list = addressService.listByUser(user.getId());
        assertEquals(2, list.size());
        // 新默认在最前，旧默认已取消
        assertEquals(second.getId(), list.get(0).getId(), "默认地址应排最前");
        assertEquals(1, list.get(0).getIsDefault());
        UserAddress old = list.stream().filter(a -> a.getId().equals(first.getId())).findFirst().orElseThrow();
        assertEquals(0, old.getIsDefault(), "旧默认地址应被取消");
    }

    /**
     * 地址字段校验：非法手机号/过短地址被拒绝
     */
    @Test
    @DisplayName("地址：非法字段被拒绝")
    void testAddressValidate() {
        BizException phoneEx = assertThrows(BizException.class,
                () -> addressService.save(user.getId(), buildAddress("张三", "123", "学校宿舍 3 栋 402", null)));
        assertEquals(400, phoneEx.getCode(), "非法手机号应返回 400");

        BizException addrEx = assertThrows(BizException.class,
                () -> addressService.save(user.getId(), buildAddress("张三", "13800000001", "短", null)));
        assertEquals(400, addrEx.getCode(), "过短地址应返回 400");
    }

    /**
     * 地址数据隔离：删除他人地址返回 404，数据不变
     */
    @Test
    @DisplayName("地址：他人地址无权删除（404）")
    void testAddressIsolation() {
        UserAddress saved = addressService.save(user.getId(), buildAddress("张三", "13800000001", "学校宿舍 3 栋 402", null));

        BizException ex = assertThrows(BizException.class, () -> addressService.delete(other.getId(), saved.getId()));
        assertEquals(404, ex.getCode(), "删除他人地址应返回 404");
        assertEquals(1, addressService.listByUser(user.getId()).size(), "地址不应被删除");
    }

    /* ==================== 商品收藏夹 ==================== */

    /**
     * 收藏切换：收藏 -> 取消 -> 再收藏（幂等翻转）
     */
    @Test
    @DisplayName("收藏：切换收藏/取消收藏")
    void testFavoriteToggle() {
        assertTrue(favoriteService.toggle(user.getId(), goodsId), "首次应为已收藏");
        assertFalse(favoriteService.toggle(user.getId(), goodsId), "再次应为已取消");
        assertTrue(favoriteService.toggle(user.getId(), goodsId), "三次应恢复已收藏");
        assertTrue(favoriteService.isFavorited(user.getId(), goodsId));
    }

    /**
     * 收藏列表：分页含商品快照，按收藏时间倒序
     */
    @Test
    @DisplayName("收藏：分页列表含商品快照")
    void testFavoritePage() {
        favoriteService.toggle(user.getId(), goodsId);
        PageResult<FavoriteVO> page = favoriteService.pageByUser(user.getId(), 1, 10);

        assertEquals(1, page.getTotal());
        FavoriteVO vo = page.getList().get(0);
        assertEquals(goodsId, vo.getGoodsId());
        assertNotNull(vo.getGoods(), "商品未删除时应带商品快照");
        assertEquals("个人中心测试用书", vo.getGoods().getName());
    }

    /**
     * 收藏数据隔离：他人收藏互不可见
     */
    @Test
    @DisplayName("收藏：用户之间互不干扰")
    void testFavoriteIsolation() {
        favoriteService.toggle(user.getId(), goodsId);
        assertEquals(0, favoriteService.pageByUser(other.getId(), 1, 10).getTotal(), "他人收藏不应可见");
    }

    /* ==================== 浏览 / 搜索历史 ==================== */

    /**
     * 浏览记录：重复浏览只刷新不新增，列表按时间倒序
     */
    @Test
    @DisplayName("浏览历史：重复浏览幂等且前移")
    void testBrowseHistory() {
        Long goods2 = createGoods("个人中心测试用书B");
        historyService.recordBrowse(user.getId(), goodsId);
        historyService.recordBrowse(user.getId(), goods2);
        // 重复浏览第一本 -> 应前移到最前，总条数仍为 2
        historyService.recordBrowse(user.getId(), goodsId);

        PageResult<BrowseHistoryVO> page = historyService.pageBrowse(user.getId(), 1, 10);
        assertEquals(2, page.getTotal(), "重复浏览不应新增记录");
        assertEquals(goodsId, page.getList().get(0).getGoodsId(), "最近浏览的商品应排最前");
    }

    /**
     * 浏览历史裁剪：仅保留最近 50 条
     */
    @Test
    @DisplayName("浏览历史：自动裁剪到 50 条")
    void testBrowseHistoryTrim() {
        for (int i = 0; i < 55; i++) {
            historyService.recordBrowse(user.getId(), createGoods("裁剪测试书" + i));
        }
        long total = historyService.pageBrowse(user.getId(), 1, 1).getTotal();
        assertTrue(total <= 50, "浏览历史应裁剪到 50 条以内，实际 " + total);
    }

    /**
     * 搜索记录：重复搜索只刷新；清空后为空
     */
    @Test
    @DisplayName("搜索历史：去重与清空")
    void testSearchHistory() {
        historyService.recordSearch(user.getId(), "spring");
        historyService.recordSearch(user.getId(), "spring");
        historyService.recordSearch(user.getId(), "java");
        List<SearchHistory> list = historyService.listSearches(user.getId());
        assertEquals(2, list.size(), "重复关键词不应新增记录");
        // 空关键词不记录
        historyService.recordSearch(user.getId(), "   ");
        assertEquals(2, historyService.listSearches(user.getId()).size());

        historyService.clearSearches(user.getId());
        assertTrue(historyService.listSearches(user.getId()).isEmpty(), "清空后应无搜索记录");
    }

    /**
     * 搜索历史裁剪：仅保留最近 10 条
     */
    @Test
    @DisplayName("搜索历史：自动裁剪到 10 条")
    void testSearchHistoryTrim() {
        for (int i = 0; i < 15; i++) {
            historyService.recordSearch(user.getId(), "kw" + i);
        }
        assertTrue(historyService.listSearches(user.getId()).size() <= 10,
                "搜索历史应裁剪到 10 条以内");
    }

    /* ==================== 站内消息 ==================== */

    /**
     * 消息发送与已读：未读计数 -> 标记已读 -> 计数归零
     */
    @Test
    @DisplayName("消息：发送/已读/未读计数")
    void testMessageFlow() {
        UserMessage msg = messageService.send(user.getId(), "下单成功", "订单 BK001 提交成功", "ORDER", null);
        assertEquals(1, messageService.unreadCount(user.getId()));

        messageService.markRead(user.getId(), msg.getId());
        assertEquals(0, messageService.unreadCount(user.getId()), "标记已读后未读数应归零");
    }

    /**
     * 消息全部已读：批量标记
     */
    @Test
    @DisplayName("消息：全部标记已读")
    void testMessageReadAll() {
        messageService.send(user.getId(), "消息1", "内容1", "ORDER", null);
        messageService.send(user.getId(), "消息2", "内容2", "PAY", null);
        assertEquals(2, messageService.unreadCount(user.getId()));

        messageService.markAllRead(user.getId());
        assertEquals(0, messageService.unreadCount(user.getId()));
    }

    /**
     * 消息数据隔离：标记他人消息已读返回 404
     */
    @Test
    @DisplayName("消息：他人消息无权操作（404）")
    void testMessageIsolation() {
        UserMessage msg = messageService.send(user.getId(), "私密消息", "仅本人可见", "SYSTEM", null);

        BizException ex = assertThrows(BizException.class, () -> messageService.markRead(other.getId(), msg.getId()));
        assertEquals(404, ex.getCode(), "标记他人消息应返回 404");
        assertEquals(1, messageService.unreadCount(user.getId()), "消息不应被他人误标已读");
    }

    /**
     * 消息分页：仅看未读过滤生效
     */
    @Test
    @DisplayName("消息：仅看未读过滤")
    void testMessageUnreadOnly() {
        UserMessage m1 = messageService.send(user.getId(), "消息1", "内容1", "ORDER", null);
        messageService.send(user.getId(), "消息2", "内容2", "PAY", null);
        messageService.markRead(user.getId(), m1.getId());

        PageResult<UserMessage> unread = messageService.pageByUser(user.getId(), true, 1, 10);
        assertEquals(1, unread.getTotal(), "未读过滤后应仅剩 1 条");
        PageResult<UserMessage> all = messageService.pageByUser(user.getId(), false, 1, 10);
        assertEquals(2, all.getTotal(), "全部消息应为 2 条");
    }

    /* ==================== 意见反馈 ==================== */

    /**
     * 反馈提交：合法内容落库（含分类），状态待审批
     */
    @Test
    @DisplayName("反馈：提交成功且状态待审批")
    void testFeedbackSubmit() {
        UserFeedback saved = feedbackService.submit(user.getId(), "SUGGEST", "希望增加图书对比功能，方便选书", "13800000001");

        assertNotNull(saved.getId());
        assertEquals("PENDING", saved.getStatus());
        assertEquals("SUGGEST", saved.getCategory());
        List<UserFeedback> list = feedbackService.listByUser(user.getId());
        assertEquals(1, list.size());
    }

    /**
     * 反馈校验：内容过短/过长被拒绝
     */
    @Test
    @DisplayName("反馈：内容长度校验")
    void testFeedbackValidate() {
        BizException shortEx = assertThrows(BizException.class,
                () -> feedbackService.submit(user.getId(), "BUG", "太短", null));
        assertEquals(400, shortEx.getCode(), "过短内容应返回 400");

        String tooLong = "长".repeat(501);
        BizException longEx = assertThrows(BizException.class,
                () -> feedbackService.submit(user.getId(), "BUG", tooLong, null));
        assertEquals(400, longEx.getCode(), "过长内容应返回 400");
    }

    /**
     * 反馈分类归一化：非法分类值回落为 OTHER
     */
    @Test
    @DisplayName("反馈：非法分类归一化为 OTHER")
    void testFeedbackCategoryNormalize() {
        UserFeedback saved = feedbackService.submit(user.getId(), "NOT_EXIST", "分类归一化测试内容不少于十字", null);
        assertEquals("OTHER", saved.getCategory(), "非法分类应归一化为 OTHER");
    }

    /**
     * 管理端全量查询：三类管理员可见全部反馈，状态筛选正确
     */
    @Test
    @DisplayName("反馈管理：全量分页查询与状态筛选")
    void testFeedbackAdminPage() {
        // 用唯一关键字限定本用例的反馈范围（隔离同库其它用例数据）
        String kw = "adminpage" + System.nanoTime();
        feedbackService.submit(user.getId(), "BUG", kw + "第一条测试反馈内容够十个字", null);
        UserFeedback replied = feedbackService.submit(other.getId(), "GOODS", kw + "第二条测试反馈内容够十个字", null);
        feedbackService.approve(replied.getId(), createAdmin(), "同意采纳，排期实现");

        // 全量查询应包含两个用户提交的 2 条反馈
        PageResult<UserFeedback> all = feedbackService.pageAll(null, null, kw, 1, 10);
        assertEquals(2, all.getTotal(), "管理端应能查看全部用户反馈");

        // 待审批筛选应命中 1 条
        PageResult<UserFeedback> pending = feedbackService.pageAll("PENDING", null, kw, 1, 10);
        assertEquals(1, pending.getTotal(), "待审批筛选应仅剩 1 条");

        // 分类筛选
        PageResult<UserFeedback> goods = feedbackService.pageAll(null, "GOODS", kw, 1, 10);
        assertEquals(1, goods.getTotal(), "GOODS 分类筛选应命中 1 条");
    }

    /**
     * 审批通过：状态流转为 APPROVED，审批人/意见/时间落库，操作日志留痕
     */
    @Test
    @DisplayName("反馈审批：通过后状态与日志落库")
    void testFeedbackApprove() {
        UserFeedback saved = feedbackService.submit(user.getId(), "SERVICE", "审批通过用例反馈内容十字以上", null);
        User admin = createAdmin();

        UserFeedback updated = feedbackService.approve(saved.getId(), admin, "感谢建议，我们会优化响应速度");

        assertEquals("APPROVED", updated.getStatus(), "审批通过后状态应为 APPROVED");
        assertEquals(admin.getId(), updated.getReplyUserId(), "审批人应落库");
        assertNotNull(updated.getReplyTime(), "审批时间应落库");

        // 操作日志应包含 SUBMIT + APPROVE 两条记录
        List<FeedbackOperateLog> logs = feedbackService.listLogs(saved.getId());
        assertEquals(2, logs.size(), "提交与审批应各留一条操作日志");
        assertEquals("SUBMIT", logs.get(0).getAction(), "首条日志应为提交");
        assertEquals("APPROVE", logs.get(1).getAction(), "末条日志应为审批通过");

        // 通知反馈用户：用户消息中心应有审批结果提醒
        PageResult<UserMessage> msgs = messageService.pageByUser(user.getId(), true, 1, 10);
        assertTrue(msgs.getTotal() >= 1, "审批后应给反馈用户发送站内消息");
    }

    /**
     * 审批驳回：状态流转为 REJECTED，驳回理由落库
     */
    @Test
    @DisplayName("反馈审批：驳回后状态与理由落库")
    void testFeedbackReject() {
        UserFeedback saved = feedbackService.submit(user.getId(), "OTHER", "审批驳回用例反馈内容十字以上", null);
        User admin = createAdmin();

        UserFeedback updated = feedbackService.reject(saved.getId(), admin, "暂不支持该功能，感谢理解");

        assertEquals("REJECTED", updated.getStatus(), "驳回后状态应为 REJECTED");
        assertEquals("暂不支持该功能，感谢理解", updated.getReply(), "驳回理由应落库");

        // 操作日志应记录 REJECT
        List<FeedbackOperateLog> logs = feedbackService.listLogs(saved.getId());
        assertEquals("REJECT", logs.get(logs.size() - 1).getAction(), "末条日志应为审批驳回");
    }

    /**
     * 防重复审批：终态反馈再次审批抛 409
     */
    @Test
    @DisplayName("反馈审批：重复审批抛 409")
    void testFeedbackApproveTwice() {
        UserFeedback saved = feedbackService.submit(user.getId(), "BUG", "重复审批用例反馈内容十字以上啊", null);
        User admin = createAdmin();

        feedbackService.approve(saved.getId(), admin, "首次审批通过");

        BizException ex = assertThrows(BizException.class,
                () -> feedbackService.reject(saved.getId(), admin, "二次审批应被拒绝"));
        assertEquals(409, ex.getCode(), "重复审批应返回 409");
    }

    /**
     * 审批异常边界：反馈不存在 404 / 审批意见非法 400
     */
    @Test
    @DisplayName("反馈审批：异常边界处理")
    void testFeedbackApproveBoundary() {
        User admin = createAdmin();

        // 不存在的反馈 → 404
        BizException notFound = assertThrows(BizException.class,
                () -> feedbackService.approve(999999L, admin, "不存在的反馈"));
        assertEquals(404, notFound.getCode(), "反馈不存在应返回 404");

        // 空审批意见 / 超长审批意见 → 400
        UserFeedback saved = feedbackService.submit(user.getId(), "SUGGEST", "异常边界用例反馈内容十字以上啊", null);
        assertThrows(BizException.class, () -> feedbackService.approve(saved.getId(), admin, " "));
        assertThrows(BizException.class, () -> feedbackService.approve(saved.getId(), admin, "长".repeat(501)));
    }

    /* ==================== 私有辅助方法 ==================== */

    /**
     * 创建测试用户
     */
    private User createUser(String prefix) {
        User u = new User();
        u.setUsername(prefix + "_" + java.util.UUID.randomUUID().toString().substring(0, 8));
        u.setPassword("$2a$10$testtesttesttesttesttest");
        u.setNickname("个人中心测试用户");
        u.setRole("USER");
        u.setStatus(1);
        userMapper.insert(u);
        return u;
    }

    /**
     * 创建测试管理员（反馈回复用）
     */
    private User createAdmin() {
        User u = new User();
        u.setUsername("admin_" + java.util.UUID.randomUUID().toString().substring(0, 8));
        u.setPassword("$2a$10$testtesttesttesttesttest");
        u.setNickname("测试管理员");
        u.setRole("ADMIN");
        u.setStatus(1);
        userMapper.insert(u);
        return u;
    }

    /**
     * 创建测试商品
     */
    private Long createGoods(String name) {
        User merchant = createUser("space_merchant");
        merchant.setRole("MERCHANT");
        GoodsForm form = new GoodsForm();
        form.setName(name);
        form.setAuthor("测试作者");
        form.setPublisher("测试出版社");
        form.setPrice(new BigDecimal("12.50"));
        form.setConditionGrade("GOOD");
        form.setConditionDesc("八成新测试用书");
        form.setCoverImage("/img/covers/cover1.svg");
        form.setCategoryId(1L);
        form.setStock(5);
        form.setStatus(1);
        return goodsService.create(form, merchant);
    }

    /**
     * 构造地址实体
     */
    private UserAddress buildAddress(String name, String phone, String address, Integer isDefault) {
        UserAddress a = new UserAddress();
        a.setReceiverName(name);
        a.setReceiverPhone(phone);
        a.setReceiverAddress(address);
        a.setIsDefault(isDefault);
        return a;
    }
}
