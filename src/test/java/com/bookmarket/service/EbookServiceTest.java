package com.bookmarket.service;

import com.bookmarket.dto.GoodsForm;
import com.bookmarket.entity.EbookFile;
import com.bookmarket.entity.User;
import com.bookmarket.exception.BizException;
import com.bookmarket.mapper.UserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 图书预览（电子书文档）模块单元测试
 *
 * <p>覆盖场景：文档上传/更换、类型白名单校验、大小校验、
 * 归属越权校验、查询链路。</p>
 *
 * @author book-market
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("图书预览文档模块测试")
class EbookServiceTest {

    @Autowired
    private EbookService ebookService;

    @Autowired
    private GoodsService goodsService;

    @Autowired
    private UserMapper userMapper;

    /** 测试用户（商家） */
    private User merchant;

    /** 越权测试用户 */
    private User other;

    /** 测试商品ID */
    private Long goodsId;

    /**
     * 每个测试前准备：商家 + 商品
     */
    @BeforeEach
    void setUp() {
        merchant = createUser("ebook_merchant", "MERCHANT");
        other = createUser("ebook_other", "MERCHANT");
        goodsId = createGoods("预览测试用书");
    }

    /**
     * 上传 PDF 文档成功：记录完整落库
     */
    @Test
    @DisplayName("上传：PDF 文档成功登记")
    void testUploadPdf() {
        EbookFile ebook = ebookService.upload(goodsId, pdfFile("测试书摘.pdf"), merchant);

        assertNotNull(ebook);
        assertEquals(goodsId, ebook.getGoodsId());
        assertEquals("PDF", ebook.getFileType());
        assertTrue(ebook.getFilePath().startsWith("vault:ebooks/"), "文件应保存到受控资源库（禁止直接下载）");

        // 查询验证
        EbookFile loaded = ebookService.getByGoodsId(goodsId);
        assertNotNull(loaded);
        assertEquals("测试书摘.pdf", loaded.getFileName());
    }

    /**
     * 重复上传：同一商品仅保留一份文档（更换语义）
     */
    @Test
    @DisplayName("上传：重复上传即更换（一商品一文档）")
    void testReplace() {
        ebookService.upload(goodsId, pdfFile("旧版.pdf"), merchant);
        ebookService.upload(goodsId, pdfFile("新版.pdf"), merchant);

        EbookFile loaded = ebookService.getByGoodsId(goodsId);
        assertEquals("新版.pdf", loaded.getFileName(), "应替换为最新上传的文档");
    }

    /**
     * 类型白名单：仅允许 PDF / TXT
     */
    @Test
    @DisplayName("校验：仅支持 PDF/TXT 类型")
    void testFileTypeWhitelist() {
        // exe 类型被拒绝
        MockMultipartFile exe = new MockMultipartFile("file", "virus.exe",
                "application/octet-stream", "xx".getBytes());
        BizException ex1 = assertThrows(BizException.class,
                () -> ebookService.upload(goodsId, exe, merchant));
        assertEquals(400, ex1.getCode());

        // TXT 类型通过
        MockMultipartFile txt = new MockMultipartFile("file", "notes.txt",
                "text/plain", "hello preview".getBytes());
        EbookFile ebook = ebookService.upload(goodsId, txt, merchant);
        assertEquals("TXT", ebook.getFileType());
    }

    /**
     * 归属校验：商家不可为他人商品上传文档（403）
     */
    @Test
    @DisplayName("归属：无权为他人商品上传文档")
    void testOwnership() {
        BizException ex = assertThrows(BizException.class,
                () -> ebookService.upload(goodsId, pdfFile("越权.pdf"), other));
        assertEquals(403, ex.getCode());
    }

    /**
     * 空文件校验：拒绝空上传
     */
    @Test
    @DisplayName("校验：空文件被拒绝")
    void testEmptyFile() {
        MockMultipartFile empty = new MockMultipartFile("file", "empty.pdf",
                "application/pdf", new byte[0]);
        BizException ex = assertThrows(BizException.class,
                () -> ebookService.upload(goodsId, empty, merchant));
        assertEquals(400, ex.getCode());
    }

    /**
     * 查询：无文档商品返回 null（页面控制预览入口）
     */
    @Test
    @DisplayName("查询：无文档返回 null")
    void testQueryMissing() {
        assertNull(ebookService.getByGoodsId(999999L));
    }

    /* ==================== 测试辅助方法 ==================== */

    /**
     * 构造 PDF 测试文件
     */
    private MockMultipartFile pdfFile(String name) {
        return new MockMultipartFile("file", name, "application/pdf", "%PDF-1.4 test".getBytes());
    }

    /**
     * 创建测试用户
     */
    private User createUser(String username, String role) {
        User user = new User();
        // 时间戳取低位随机后缀，保证账号总长不超过 username 字段上限（30 字符）
        user.setUsername(username + "_" + java.util.UUID.randomUUID().toString().substring(0, 8));
        user.setPassword("$2a$10$testtesttesttesttesttest");
        user.setNickname("预览测试用户");
        user.setRole(role);
        user.setStatus(1);
        userMapper.insert(user);
        return user;
    }

    /**
     * 创建测试商品
     */
    private Long createGoods(String name) {
        GoodsForm form = new GoodsForm();
        form.setName(name);
        form.setAuthor("测试作者");
        form.setPublisher("测试出版社");
        form.setPrice(new BigDecimal("9.90"));
        form.setConditionGrade("NEW");
        form.setConditionDesc("全新预览测试用书");
        form.setCoverImage("/img/covers/cover1.svg");
        form.setCategoryId(1L);
        form.setStock(3);
        form.setStatus(1);
        return goodsService.create(form, merchant);
    }
}
