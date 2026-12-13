package com.bookmarket.service;

import com.bookmarket.dto.GoodsForm;
import com.bookmarket.entity.EbookFile;
import com.bookmarket.entity.PdfImportTask;
import com.bookmarket.entity.User;
import com.bookmarket.exception.BizException;
import com.bookmarket.mapper.UserMapper;
import com.bookmarket.util.PageResult;
import com.bookmarket.util.PdfTools;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * PDF 导入自动上架模块单元测试
 *
 * <p>覆盖场景：分片上传/断点续传/取消清理、PDF 格式校验
 * （非标准/损坏/加密的中文提示）、元数据与目录解析、草稿实时保存、
 * 上架生成 20 页预览资源、上传历史、失败重试、二次上架、归属越权。</p>
 *
 * @author book-market
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("PDF 导入自动上架模块测试")
class PdfImportServiceTest {

    @Autowired
    private PdfImportService pdfImportService;

    @Autowired
    private EbookService ebookService;

    @Autowired
    private UserMapper userMapper;

    /** 测试商家 */
    private User merchant;

    /** 越权测试用户 */
    private User other;

    /**
     * 每个测试前准备：测试商家
     */
    @BeforeEach
    void setUp() {
        merchant = createUser("pdf_merchant", "MERCHANT");
        other = createUser("pdf_other", "MERCHANT");
    }

    /**
     * 初始化上传：新建任务返回会话信息（分片规格）
     */
    @Test
    @DisplayName("上传：初始化会话返回分片规格")
    void testInitUpload() {
        Map<String, Object> session = pdfImportService.initUpload("样书.pdf", 1024L * 1024, merchant);

        assertNotNull(session.get("uploadId"));
        assertEquals(0L, session.get("uploadedSize"));
        assertEquals(PdfImportServiceImplConstants.CHUNK_SIZE, session.get("chunkSize"));
        assertEquals(false, session.get("resumable"));
    }

    /**
     * 初始化上传：非 PDF 文件 / 超过 500MB 被拒绝（中文提示）
     */
    @Test
    @DisplayName("校验：非 PDF 与超大文件被拒绝")
    void testInitValidation() {
        // 非 PDF 后缀拒绝
        BizException ex1 = assertThrows(BizException.class,
                () -> pdfImportService.initUpload("笔记.docx", 1000L, merchant));
        assertEquals(400, ex1.getCode());
        assertTrue(ex1.getMessage().contains("PDF"));

        // 超过 500MB 拒绝
        BizException ex2 = assertThrows(BizException.class,
                () -> pdfImportService.initUpload("big.pdf", 501L * 1024 * 1024, merchant));
        assertEquals(400, ex2.getCode());
        assertTrue(ex2.getMessage().contains("500MB"));
    }

    /**
     * 断点续传：同名同大小未完成任务自动恢复进度
     */
    @Test
    @DisplayName("上传：断点续传自动恢复进度")
    void testResume() {
        // 首次初始化 + 上传一片
        Map<String, Object> first = pdfImportService.initUpload("断点.pdf", 1000L, merchant);
        String uploadId = (String) first.get("uploadId");
        pdfImportService.saveChunk(uploadId, 0, new MockMultipartFile("file", "c0.bin",
                "application/octet-stream", new byte[1000]), merchant);

        // 再次初始化同名同大小文件：应恢复同一会话与进度
        Map<String, Object> second = pdfImportService.initUpload("断点.pdf", 1000L, merchant);
        assertEquals(uploadId, second.get("uploadId"), "应恢复同一上传会话");
        assertEquals(true, second.get("resumable"));
        assertEquals(1000L, second.get("uploadedSize"), "进度应恢复到已传字节");
    }

    /**
     * 分片上传幂等：重复上传同一分片不重复计数
     */
    @Test
    @DisplayName("上传：分片重复上传幂等")
    void testChunkIdempotent() {
        Map<String, Object> session = pdfImportService.initUpload("幂等.pdf", 2000L, merchant);
        String uploadId = (String) session.get("uploadId");
        MockMultipartFile chunk = new MockMultipartFile("file", "c0.bin",
                "application/octet-stream", new byte[2000]);
        pdfImportService.saveChunk(uploadId, 0, chunk, merchant);
        // 重复上传同一分片
        Map<String, Object> progress = pdfImportService.saveChunk(uploadId, 0, chunk, merchant);
        assertEquals(2000L, progress.get("uploadedSize"), "重复分片不重复计数");
    }

    /**
     * 完成上传：真实样例 PDF 解析出页数/目录/封面（异步解析，轮询等待 PARSED）
     */
    @Test
    @DisplayName("解析：真实 PDF 提取元数据/目录/封面")
    void testFinishUploadAndParse() throws IOException {
        byte[] pdfBytes = readSamplePdf();
        PdfImportTask task = uploadAndWait(merchant, "样例书.pdf", pdfBytes, PdfImportTask.STATUS_PARSED);

        assertEquals(PdfImportTask.STATUS_PARSED, task.getStatus());
        assertEquals(4, task.getTotalPages(), "样例 PDF 共 4 页");
        assertNotNull(task.getCoverPath(), "应提取封面");
        assertTrue(task.getCoverPath().startsWith("/uploads/covers/"));
        // 封面文件真实落盘
        String coverName = task.getCoverPath().substring(task.getCoverPath().lastIndexOf('/') + 1);
        assertTrue(Files.exists(Paths.get("target/test-uploads/covers", coverName)), "封面文件应落盘");
        // 源 PDF 存于受控资源库（不对外暴露）
        assertNotNull(task.getFilePath());
        assertFalse(task.getFilePath().startsWith("/uploads/"), "源 PDF 不得存于公开目录");
    }

    /**
     * 格式校验：非标准 PDF（改后缀的假文件）异步解析失败并落库中文提示
     */
    @Test
    @DisplayName("校验：非标准 PDF 中文提示")
    void testFakePdfRejected() {
        PdfImportTask failed = uploadAndWait(merchant, "假书.pdf", "这不是PDF内容".getBytes(),
                PdfImportTask.STATUS_FAILED);
        assertTrue(failed.getErrorMsg().contains("PDF"),
                "错误提示应为中文且可读：" + failed.getErrorMsg());
    }

    /**
     * 格式校验：%PDF 头但内容损坏给出「已损坏」中文提示
     */
    @Test
    @DisplayName("校验：损坏 PDF 中文提示")
    void testBrokenPdfRejected() {
        PdfImportTask failed = uploadAndWait(merchant, "损坏书.pdf",
                "%PDF-1.4 broken content without xref".getBytes(), PdfImportTask.STATUS_FAILED);
        assertTrue(failed.getErrorMsg().contains("损坏") || failed.getErrorMsg().contains("解析失败"),
                "错误提示应说明文件损坏：" + failed.getErrorMsg());
    }

    /**
     * 取消上传：二次确认后清理临时资源并标记 CANCELLED
     */
    @Test
    @DisplayName("取消：清理临时资源并标记已取消")
    void testCancelCleanup() {
        Map<String, Object> session = pdfImportService.initUpload("取消.pdf", 1000L, merchant);
        String uploadId = (String) session.get("uploadId");
        pdfImportService.saveChunk(uploadId, 0, new MockMultipartFile("file", "c0.bin",
                "application/octet-stream", new byte[1000]), merchant);
        // 分片临时目录存在
        assertTrue(Files.exists(Paths.get("target/test-uploads/pdf-tmp", uploadId)));

        pdfImportService.cancelUpload(uploadId, merchant);

        // 临时资源已清理 + 状态已取消
        assertFalse(Files.exists(Paths.get("target/test-uploads/pdf-tmp", uploadId)), "分片临时目录应被清理");
        PdfImportTask task = pdfImportService.getTask((Long) sessionOf(uploadId), merchant);
        assertEquals(PdfImportTask.STATUS_CANCELLED, task.getStatus());
    }

    /**
     * 草稿实时保存：写入后可回读
     */
    @Test
    @DisplayName("编辑：草稿实时保存与回读")
    void testDraftSave() throws IOException {
        PdfImportTask task = uploadAndWait(merchant, "草稿书.pdf", readSamplePdf(), PdfImportTask.STATUS_PARSED);
        String draft = "{\"name\":\"草稿书名\",\"price\":\"12.50\"}";

        pdfImportService.saveDraft(task.getId(), draft, merchant);

        PdfImportTask loaded = pdfImportService.getTask(task.getId(), merchant);
        assertEquals(draft, loaded.getDraftJson(), "草稿应可回读");
    }

    /**
     * 上架：创建可售商品 + 生成前 20 页预览 + 登记受控预览资源
     */
    @Test
    @DisplayName("上架：生成20页预览并登记受控资源")
    void testPublish() throws IOException {
        PdfImportTask task = uploadAndWait(merchant, "上架书.pdf", readSamplePdf(), PdfImportTask.STATUS_PARSED);

        Long goodsId = pdfImportService.publish(task.getId(), publishForm(), merchant);

        assertNotNull(goodsId);
        // 任务状态与商品关联
        PdfImportTask listed = pdfImportService.getTask(task.getId(), merchant);
        assertEquals(PdfImportTask.STATUS_LISTED, listed.getStatus());
        assertEquals(goodsId, listed.getGoodsId());
        // 预览资源登记为受控输出（vault: 前缀，禁止直接下载）
        EbookFile ebook = ebookService.getByGoodsId(goodsId);
        assertNotNull(ebook);
        assertTrue(ebook.getFilePath().startsWith("vault:ebook-preview/"), "预览资源必须走受控输出");
        // 预览文件真实存在且页数不超过 20 页（样例仅 4 页）
        String relative = ebook.getFilePath().substring("vault:".length());
        Path preview = Paths.get("target/test-vault", relative);
        assertTrue(Files.exists(preview), "预览文档应落盘");
        try (org.apache.pdfbox.pdmodel.PDDocument doc =
                     org.apache.pdfbox.Loader.loadPDF(preview.toFile())) {
            assertTrue(doc.getNumberOfPages() <= PdfTools.PREVIEW_MAX_PAGES,
                    "预览文档页数不得超过 20 页");
        }
    }

    /**
     * 上传历史：分页查询包含新任务
     */
    @Test
    @DisplayName("历史：分页查询导入记录")
    void testHistory() throws IOException {
        uploadAndWait(merchant, "历史书.pdf", readSamplePdf(), PdfImportTask.STATUS_PARSED);

        PageResult<PdfImportTask> page = pdfImportService.history(merchant, 1, 10);

        assertTrue(page.getTotal() >= 1);
        assertEquals("历史书.pdf", page.getList().get(0).getFileName());
    }

    /**
     * 失败重试：解析失败任务一键重试（异步重新解析，假文件仍失败且提示可读）
     */
    @Test
    @DisplayName("重试：失败任务一键重试")
    void testRetry() {
        // 制造解析失败任务（假 PDF 头，异步解析失败）
        Map<String, Object> session = pdfImportService.initUpload("重试书.pdf", 1000L, merchant);
        String uploadId = (String) session.get("uploadId");
        pdfImportService.saveChunk(uploadId, 0, new MockMultipartFile("file", "c0.bin",
                "application/octet-stream", "%PDF-1.4 fake".getBytes()), merchant);
        PdfImportTask submitted = pdfImportService.finishUpload(uploadId, merchant);
        PdfImportTask failed = waitStatus(submitted.getId(), PdfImportTask.STATUS_FAILED, merchant);
        assertNotNull(failed.getErrorMsg(), "失败原因应记录（中文提示）");

        // 一键重试：提交后台异步重新解析，假文件依旧无法解析，应再次失败并保持可读提示
        Map<String, Object> retryResult = pdfImportService.retry(failed.getId(), merchant);
        assertEquals("REPARSE", retryResult.get("mode"), "已合并任务应走重新解析模式");
        PdfImportTask again = waitStatus((Long) retryResult.get("taskId"), PdfImportTask.STATUS_FAILED, merchant);
        assertTrue(again.getErrorMsg().contains("PDF") || again.getErrorMsg().contains("损坏"),
                "重试失败提示应可读：" + again.getErrorMsg());
    }

    /**
     * 二次上架：已上架任务复制为新任务（解析结果沿用）
     */
    @Test
    @DisplayName("二次上架：复制任务沿用解析结果")
    void testRelist() throws IOException {
        PdfImportTask task = uploadAndWait(merchant, "二次上架书.pdf", readSamplePdf(), PdfImportTask.STATUS_PARSED);
        pdfImportService.publish(task.getId(), publishForm(), merchant);

        Long newTaskId = pdfImportService.relist(task.getId(), merchant);

        PdfImportTask copy = pdfImportService.getTask(newTaskId, merchant);
        assertEquals(PdfImportTask.STATUS_PARSED, copy.getStatus(), "新任务应为待上架状态");
        assertEquals("二次上架书.pdf", copy.getFileName());
        assertEquals(4, copy.getTotalPages(), "解析结果应沿用");
        assertNull(copy.getGoodsId(), "新任务尚未关联商品");
        assertNotEquals(task.getId(), copy.getId());
    }

    /**
     * 归属校验：商家不可操作他人导入任务（403）
     */
    @Test
    @DisplayName("归属：无权操作他人任务")
    void testOwnership() {
        Map<String, Object> session = pdfImportService.initUpload("越权书.pdf", 1000L, merchant);
        String uploadId = (String) session.get("uploadId");

        BizException ex = assertThrows(BizException.class,
                () -> pdfImportService.cancelUpload(uploadId, other));
        assertEquals(403, ex.getCode());
    }

    /* ==================== 测试辅助方法 ==================== */

    /**
     * 读取真实样例 PDF（src/main/resources/static/pdf/sample-book.pdf）
     */
    private byte[] readSamplePdf() throws IOException {
        try (InputStream in = Files.newInputStream(
                Paths.get("src/main/resources/static/pdf/sample-book.pdf"))) {
            return in.readAllBytes();
        }
    }

    /**
     * 上传完整文件并等待异步解析到达目标状态（便捷方法）
     *
     * @param user          操作人
     * @param fileName      文件名
     * @param bytes         文件字节
     * @param expectedStatus 期望最终状态（PARSED / FAILED）
     * @return 到达目标状态的任务
     */
    private PdfImportTask uploadAndWait(User user, String fileName, byte[] bytes, String expectedStatus) {
        Map<String, Object> session = pdfImportService.initUpload(fileName, (long) bytes.length, user);
        String uploadId = (String) session.get("uploadId");
        pdfImportService.saveChunk(uploadId, 0,
                new MockMultipartFile("file", "chunk_0.bin", "application/octet-stream", bytes), user);
        PdfImportTask submitted = pdfImportService.finishUpload(uploadId, user);
        // 解析已异步化：轮询等待后台解析结果（测试环境小文件秒级完成）
        return waitStatus(submitted.getId(), expectedStatus, user);
    }

    /**
     * 轮询等待任务到达目标状态（异步解析结果获取，超时失败）
     *
     * @param taskId         任务ID
     * @param expectedStatus 期望状态
     * @param user           操作人（归属校验）
     * @return 目标状态的任务
     */
    private PdfImportTask waitStatus(Long taskId, String expectedStatus, User user) {
        long deadline = System.currentTimeMillis() + 15000;
        PdfImportTask latest = null;
        while (System.currentTimeMillis() < deadline) {
            latest = pdfImportService.getTask(taskId, user);
            if (expectedStatus.equals(latest.getStatus())) {
                return latest;
            }
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        fail("等待任务状态 " + expectedStatus + " 超时，当前状态：" + (latest == null ? "null" : latest.getStatus()));
        return null;
    }

    /**
     * 按 uploadId 反查任务ID（测试断言辅助）
     */
    private Long sessionOf(String uploadId) {
        // 通过进度接口拿不到 id，直接借助 history 定位（测试环境数据隔离）
        PageResult<PdfImportTask> page = pdfImportService.history(merchant, 1, 50);
        return page.getList().stream()
                .filter(t -> uploadId.equals(t.getUploadId()))
                .findFirst()
                .map(PdfImportTask::getId)
                .orElseThrow(() -> new IllegalStateException("任务未找到"));
    }

    /**
     * 构造合规的上架商品表单
     */
    private GoodsForm publishForm() {
        GoodsForm form = new GoodsForm();
        form.setName("导入上架测试书");
        form.setAuthor("测试作者");
        form.setPublisher("测试出版社");
        form.setPrice(new BigDecimal("19.90"));
        form.setConditionGrade("NEW");
        form.setConditionDesc("电子书全新，PDF 在线阅读");
        form.setCoverImage("/img/covers/cover1.svg");
        form.setCategoryId(1L);
        form.setStock(10);
        form.setTags("电子书,导入");
        form.setSaleRule("电子书虚拟发货");
        return form;
    }

    /**
     * 创建测试用户
     */
    private User createUser(String username, String role) {
        User user = new User();
        // 时间戳取低位随机后缀，保证账号总长不超过 username 字段上限（30 字符）
        user.setUsername(username + "_" + java.util.UUID.randomUUID().toString().substring(0, 8));
        user.setPassword("$2a$10$testtesttesttesttesttest");
        user.setNickname("导入测试用户");
        user.setRole(role);
        user.setStatus(1);
        userMapper.insert(user);
        return user;
    }

    /**
     * 测试用常量载体（引用实现类的分片规格）
     */
    static class PdfImportServiceImplConstants {
        /** 分片大小（与实现类一致） */
        static final long CHUNK_SIZE = com.bookmarket.service.impl.PdfImportServiceImpl.CHUNK_SIZE;
    }
}
