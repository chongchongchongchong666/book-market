package com.bookmarket.service.impl;

import com.bookmarket.dto.GoodsForm;
import com.bookmarket.entity.EbookFile;
import com.bookmarket.entity.PdfImportTask;
import com.bookmarket.entity.User;
import com.bookmarket.exception.BizException;
import com.bookmarket.mapper.EbookFileMapper;
import com.bookmarket.mapper.PdfImportTaskMapper;
import com.bookmarket.service.GoodsService;
import com.bookmarket.service.OperateLogService;
import com.bookmarket.service.PdfImportService;
import com.bookmarket.util.PageResult;
import com.bookmarket.util.PdfTools;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * PDF 导入自动上架业务层实现类
 *
 * <p>核心链路：分片上传（断点续传/取消清理）→ 合并 → PDF 校验与解析
 * （封面/书名/作者/页数/目录）→ 草稿实时保存 → 上架生成前 20 页预览资源。
 * 大文件（≤500MB）全程流式读写 + PDFBox 延迟加载，杜绝内存溢出。</p>
 *
 * @author book-market
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PdfImportServiceImpl implements PdfImportService {

    /** PDF 导入任务 Mapper */
    private final PdfImportTaskMapper taskMapper;

    /** 电子书资源 Mapper（上架时登记预览文档） */
    private final EbookFileMapper ebookFileMapper;

    /** 商品业务层（创建可售商品） */
    private final GoodsService goodsService;

    /** 操作日志服务（导入留痕） */
    private final OperateLogService operateLogService;

    /** PDF 异步解析工作器（合并/校验/解析后台执行） */
    private final PdfImportWorker pdfWorker;

    /** 公开上传目录（封面图等对外展示资源） */
    @Value("${book.upload-dir:./uploads}")
    private String uploadDir;

    /** 受控资源库目录（完整源 PDF / 预览文档，永不对外静态映射） */
    @Value("${book.vault-dir:./data/vault}")
    private String vaultDir;

    /** 单文件大小上限：500MB */
    public static final long MAX_FILE_SIZE = 500L * 1024 * 1024;

    /** 分片大小：2MB（前端按此切片，兼顾请求体积与上传轮次） */
    public static final long CHUNK_SIZE = 2L * 1024 * 1024;

    /** 单用户磁盘配额（MB），防止分片上传写满磁盘 */
    @Value("${book.pdf.user-quota-mb:2048}")
    private long userQuotaMb;

    /* ==================== 分片上传（断点续传） ==================== */

    /**
     * 初始化分片上传（同名同大小的未完成任务自动恢复，实现断点续传）
     *
     * @param fileName 原始文件名
     * @param fileSize 文件大小（字节）
     * @param user     当前商家
     * @return 上传会话信息
     */
    @Override
    public Map<String, Object> initUpload(String fileName, Long fileSize, User user) {
        // 1. 文件名与大小基础校验（类型白名单 + 500MB 上限）
        if (fileName == null || !fileName.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            throw new BizException(400, "仅支持上传 PDF 格式的书籍文件（.pdf）");
        }
        if (fileSize == null || fileSize <= 0) {
            throw new BizException(400, "文件大小不合法，请重新选择文件");
        }
        if (fileSize > MAX_FILE_SIZE) {
            throw new BizException(400, "文件大小超过 500MB 限制，请压缩或拆分书籍后重新上传");
        }
        // 2. 断点续传恢复：查找同用户同名同大小的上传中任务
        PdfImportTask resumable = taskMapper.selectResumable(user.getId(), fileName, fileSize);
        PdfImportTask task;
        if (resumable != null) {
            task = resumable;
            log.info("断点续传恢复：uploadId={}, uploadedSize={}", task.getUploadId(), task.getUploadedSize());
        } else {
            // 3. 单用户磁盘配额校验（新建任务前，防止多任务并发写满磁盘）
            long used = taskMapper.sumActiveFileSizeByUser(user.getId());
            long quota = userQuotaMb * 1024 * 1024;
            if (used + fileSize > quota) {
                throw new BizException(400, "导入空间不足：您已占用约 " + (used / 1024 / 1024)
                        + "MB，配额上限 " + userQuotaMb + "MB，请先清理历史任务");
            }
            // 4. 新建上传任务（UPLOADING 状态）
            task = new PdfImportTask();
            task.setUploadId(UUID.randomUUID().toString().replace("-", "") + System.currentTimeMillis() % 100000);
            task.setUserId(user.getId());
            task.setFileName(fileName);
            task.setFileSize(fileSize);
            task.setUploadedSize(0L);
            task.setStatus(PdfImportTask.STATUS_UPLOADING);
            taskMapper.insert(task);
        }
        // 5. 返回会话信息（含分片规格，前端据此切片）
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("uploadId", task.getUploadId());
        result.put("uploadedSize", task.getUploadedSize());
        result.put("fileSize", fileSize);
        result.put("chunkSize", CHUNK_SIZE);
        result.put("totalChunks", (fileSize + CHUNK_SIZE - 1) / CHUNK_SIZE);
        result.put("resumable", resumable != null);
        return result;
    }

    /**
     * 保存单个分片（幂等：分片已存在且大小一致直接跳过，支持重复请求容错）
     *
     * @param uploadId 上传会话ID
     * @param index    分片序号
     * @param file     分片文件
     * @param user     当前商家
     * @return 上传进度
     */
    @Override
    public Map<String, Object> saveChunk(String uploadId, int index, MultipartFile file, User user) {
        PdfImportTask task = requireTask(uploadId, user);
        if (!PdfImportTask.STATUS_UPLOADING.equals(task.getStatus())) {
            throw new BizException(400, "当前任务不在上传中状态，无法继续上传分片");
        }
        if (file == null || file.isEmpty()) {
            throw new BizException(400, "分片内容为空，请重试");
        }
        // 分片序号上下界校验（防止越界写入大量垃圾分片撑爆磁盘）
        long totalChunks = (task.getFileSize() + CHUNK_SIZE - 1) / CHUNK_SIZE;
        if (index < 0 || index >= totalChunks) {
            throw new BizException(400, "分片序号不合法");
        }
        if (file.getSize() > CHUNK_SIZE) {
            throw new BizException(400, "单个分片大小不能超过 2MB");
        }
        File chunkDir = chunkDir(uploadId);
        if (!chunkDir.exists() && !chunkDir.mkdirs()) {
            throw new BizException(500, "临时目录创建失败");
        }
        File chunk = new File(chunkDir, "chunk_" + index);
        try {
            // 幂等保护：同一分片重复上传（网络重试）直接跳过写盘
            if (chunk.exists() && chunk.length() == file.getSize()) {
                log.info("分片已存在跳过：uploadId={}, index={}", uploadId, index);
            } else {
                file.transferTo(chunk.getAbsoluteFile());
            }
            // 已上传总量 = 分片目录实际字节和（天然抗重复计数）
            long uploaded = sumChunks(chunkDir);
            // 总量超出声明文件大小时拒绝（防止伪造 fileSize 绕过单文件上限）
            if (uploaded > task.getFileSize()) {
                throw new BizException(400, "上传数据超出声明的文件大小，请重新上传");
            }
            taskMapper.updateUploadedSize(uploadId, Math.min(uploaded, task.getFileSize()));
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("uploadedSize", Math.min(uploaded, task.getFileSize()));
            result.put("progress", Math.min(100, uploaded * 100 / Math.max(1, task.getFileSize())));
            return result;
        } catch (IOException e) {
            log.error("分片保存失败：uploadId={}, index={}", uploadId, index, e);
            throw new BizException(500, "分片保存失败，请重试");
        }
    }

    /**
     * 查询上传进度
     *
     * @param uploadId 上传会话ID
     * @param user     当前商家
     * @return 进度信息
     */
    @Override
    public Map<String, Object> getProgress(String uploadId, User user) {
        PdfImportTask task = requireTask(uploadId, user);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("uploadId", uploadId);
        result.put("uploadedSize", task.getUploadedSize());
        result.put("fileSize", task.getFileSize());
        result.put("status", task.getStatus());
        return result;
    }

    /**
     * 完成上传：分片完整性校验（同步秒回）→ 提交后台异步解析任务
     *
     * <p>解析异步化核心：合并/校验/元数据/封面等重负载链路交由
     * {@link PdfImportWorker} 在线程池执行，本接口立即返回 PARSING 状态任务，
     * 前端轮询任务状态获取解析结果（PARSED/FAILED），不再长时间占用请求。</p>
     *
     * @param uploadId 上传会话ID
     * @param user     当前商家
     * @return 已进入解析中的任务（状态 PARSING）
     */
    @Override
    public PdfImportTask finishUpload(String uploadId, User user) {
        PdfImportTask task = requireTask(uploadId, user);
        if (!PdfImportTask.STATUS_UPLOADING.equals(task.getStatus())) {
            throw new BizException(400, "当前任务状态不支持完成上传");
        }
        // 1. 分片完整性校验（同步快速反馈，缺失分片前端可继续续传）
        long totalChunks = (task.getFileSize() + CHUNK_SIZE - 1) / CHUNK_SIZE;
        File chunkDir = chunkDir(uploadId);
        for (int i = 0; i < totalChunks; i++) {
            if (!new File(chunkDir, "chunk_" + i).exists()) {
                throw new BizException(400, "上传分片不完整（缺少第 " + (i + 1) + " 片），请继续上传后再完成");
            }
        }
        // 2. 状态置为解析中（PARSING），提交后台异步解析
        taskMapper.updateStatus(task.getId(), PdfImportTask.STATUS_PARSING, null);
        task.setStatus(PdfImportTask.STATUS_PARSING);
        pdfWorker.processParse(task.getId());
        log.info("解析任务已提交（异步）：uploadId={}, taskId={}", uploadId, task.getId());
        return task;
    }

    /**
     * 取消上传：清理分片临时资源并标记任务取消（保留记录可追溯）
     *
     * @param uploadId 上传会话ID
     * @param user     当前商家
     */
    @Override
    public void cancelUpload(String uploadId, User user) {
        PdfImportTask task = requireTask(uploadId, user);
        // 仅上传中/解析中的任务允许取消
        if (PdfImportTask.STATUS_LISTED.equals(task.getStatus())) {
            throw new BizException(400, "任务已上架，无法取消");
        }
        deleteDirQuietly(chunkDir(uploadId));
        taskMapper.updateStatus(task.getId(), PdfImportTask.STATUS_CANCELLED, "用户主动取消上传，临时资源已清理");
        log.info("上传已取消并清理临时资源：uploadId={}", uploadId);
    }

    /* ==================== 草稿与上架 ==================== */

    /**
     * 实时保存商品信息草稿
     *
     * @param taskId    任务ID
     * @param draftJson 草稿 JSON
     * @param user      当前商家
     * @return 任务实体
     */
    @Override
    public PdfImportTask saveDraft(Long taskId, String draftJson, User user) {
        PdfImportTask task = requireTaskById(taskId, user);
        if (PdfImportTask.STATUS_LISTED.equals(task.getStatus())) {
            throw new BizException(400, "任务已上架，草稿不可再修改");
        }
        if (draftJson != null && draftJson.length() > 4000) {
            throw new BizException(400, "草稿内容过长，请精简商品描述后保存");
        }
        taskMapper.updateDraft(taskId, draftJson);
        task.setDraftJson(draftJson);
        return task;
    }

    /**
     * 上架：创建可售商品 + 复用预生成的 20 页在线预览（版权保护）+ 登记预览资源
     *
     * <p>性能优化：预览文档在解析阶段已生成（{@link PdfImportWorker}），
     * 上架直接登记复用，秒级完成；仅历史任务（无预生成预览）才兜底同步生成。</p>
     *
     * @param taskId 任务ID
     * @param form   商品信息表单（全量校验）
     * @param user   当前商家
     * @return 新增商品ID
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long publish(Long taskId, GoodsForm form, User user) {
        PdfImportTask task = requireTaskById(taskId, user);
        if (!PdfImportTask.STATUS_PARSED.equals(task.getStatus())) {
            throw new BizException(400, "当前任务尚未解析完成，无法上架（失败任务请先一键重试）");
        }
        if (task.getFilePath() == null || !vaultFile(task.getFilePath()).exists()) {
            throw new BizException(400, "源文件已丢失，请重新上传后再上架");
        }
        // 1. 创建商品（status=1 可售，全平台商品列表/检索立即可见）
        form.setStatus(1);
        if (form.getCoverImage() == null || form.getCoverImage().isBlank()) {
            form.setCoverImage(task.getCoverPath());
        }
        Long goodsId = goodsService.create(form, user);
        // 2. 前 20 页在线预览：优先复用解析阶段预生成的文档（免二次加载大文件）
        String previewName = task.getPreviewPath();
        File previewFile = previewName == null ? null : vaultFile(previewName);
        if (previewFile == null || !previewFile.exists()) {
            // 兜底：历史任务无预生成预览时同步生成（源 PDF 永不对外提供）
            previewName = "ebook-preview/" + uuidName() + ".pdf";
            previewFile = vaultFile(previewName);
            PdfTools.buildPreview(vaultFile(task.getFilePath()), previewFile, PdfTools.PREVIEW_MAX_PAGES);
        }
        // 3. 登记预览资源（vault: 前缀 = 受控输出，禁止直接下载）
        EbookFile ebook = new EbookFile();
        ebook.setGoodsId(goodsId);
        ebook.setFileName((task.getTitle() != null ? task.getTitle() : task.getFileName()) + "（在线试读前" + PdfTools.PREVIEW_MAX_PAGES + "页）");
        ebook.setFilePath("vault:" + previewName);
        ebook.setFileType("PDF");
        ebook.setFileSize(previewFile.length() / 1024);
        if (ebookFileMapper.selectByGoodsId(goodsId) != null) {
            ebookFileMapper.update(ebook);
        } else {
            ebookFileMapper.insert(ebook);
        }
        // 4. 任务关联商品并置为已上架
        taskMapper.updateGoodsId(taskId, goodsId);
        taskMapper.updateStatus(taskId, PdfImportTask.STATUS_LISTED, null);
        // 5. 操作留痕（导入来源可追溯）
        operateLogService.record(user, goodsId, form.getName(), "IMPORT",
                String.format("PDF 导入上架：%s（共 %s 页，在线试读前 %d 页）",
                        task.getFileName(), task.getTotalPages(), PdfTools.PREVIEW_MAX_PAGES));
        log.info("PDF 导入上架成功：taskId={}, goodsId={}, file={}", taskId, goodsId, task.getFileName());
        return goodsId;
    }

    /* ==================== 历史 / 重试 / 二次上架 ==================== */

    /**
     * 分页查询上传/导入历史
     *
     * @param user     当前商家
     * @param page     页码
     * @param pageSize 每页条数
     * @return 分页结果
     */
    @Override
    public PageResult<PdfImportTask> history(User user, int page, int pageSize) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(50, Math.max(1, pageSize));
        long total = taskMapper.countByUser(user.getId());
        List<PdfImportTask> list = taskMapper.selectPageByUser(user.getId(), (safePage - 1) * safeSize, safeSize);
        return new PageResult<>(safePage, safeSize, total, list);
    }

    /**
     * 查询任务详情（编辑回显）
     *
     * @param taskId 任务ID
     * @param user   当前商家
     * @return 任务实体
     */
    @Override
    public PdfImportTask getTask(Long taskId, User user) {
        return requireTaskById(taskId, user);
    }

    /**
     * 失败任务一键重试：已合并文件提交后台重新解析；未合并则提示恢复分片上传
     *
     * @param taskId 任务ID
     * @param user   当前商家
     * @return 重试结果（RESUME_UPLOAD=恢复续传 / REPARSE=后台重新解析）
     */
    @Override
    public Map<String, Object> retry(Long taskId, User user) {
        PdfImportTask task = requireTaskById(taskId, user);
        if (!PdfImportTask.STATUS_FAILED.equals(task.getStatus())) {
            throw new BizException(400, "仅失败的任务支持重试");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        // 未合并（上传阶段失败）：恢复分片上传流程
        if (task.getFilePath() == null) {
            taskMapper.updateStatus(taskId, PdfImportTask.STATUS_UPLOADING, null);
            result.put("mode", "RESUME_UPLOAD");
            result.put("uploadedSize", task.getUploadedSize());
            result.put("uploadId", task.getUploadId());
            return result;
        }
        // 已合并（解析阶段失败）：提交后台异步重新解析（前端轮询结果）
        taskMapper.updateStatus(taskId, PdfImportTask.STATUS_PARSING, null);
        pdfWorker.processParse(taskId);
        log.info("重新解析任务已提交（异步）：taskId={}", taskId);
        result.put("mode", "REPARSE");
        result.put("taskId", taskId);
        return result;
    }

    /**
     * 二次上架：复制已上架任务为新任务（解析结果与草稿沿用，进入编辑步骤确认后重新上架）
     *
     * @param taskId 任务ID
     * @param user   当前商家
     * @return 新任务ID
     */
    @Override
    public Long relist(Long taskId, User user) {
        PdfImportTask old = requireTaskById(taskId, user);
        if (!PdfImportTask.STATUS_LISTED.equals(old.getStatus())) {
            throw new BizException(400, "仅已上架的任务支持二次上架");
        }
        // 复制解析结果与草稿（引用同一份受控源文件，预览文档上架时重新生成）
        PdfImportTask copy = new PdfImportTask();
        copy.setUploadId(UUID.randomUUID().toString().replace("-", "") + System.currentTimeMillis() % 100000);
        copy.setUserId(user.getId());
        copy.setFileName(old.getFileName());
        copy.setFileSize(old.getFileSize());
        copy.setUploadedSize(old.getFileSize());
        copy.setStatus(PdfImportTask.STATUS_PARSED);
        copy.setFilePath(old.getFilePath());
        copy.setTitle(old.getTitle());
        copy.setAuthor(old.getAuthor());
        copy.setPublisher(old.getPublisher());
        copy.setTotalPages(old.getTotalPages());
        copy.setTocJson(old.getTocJson());
        copy.setCoverPath(old.getCoverPath());
        copy.setPreviewPath(old.getPreviewPath());
        copy.setDraftJson(old.getDraftJson());
        taskMapper.insert(copy);
        log.info("二次上架任务已创建：from taskId={} to taskId={}", taskId, copy.getId());
        return copy.getId();
    }

    /* ==================== 私有辅助方法 ==================== */

    /**
     * 按上传会话ID加载任务并校验归属
     *
     * @param uploadId 上传会话ID
     * @param user     当前商家
     * @return 任务实体
     */
    private PdfImportTask requireTask(String uploadId, User user) {
        PdfImportTask task = taskMapper.selectByUploadId(uploadId);
        if (task == null) {
            throw new BizException(404, "上传任务不存在或已过期");
        }
        checkOwnership(task, user);
        return task;
    }

    /**
     * 按任务ID加载任务并校验归属
     *
     * @param taskId 任务ID
     * @param user   当前商家
     * @return 任务实体
     */
    private PdfImportTask requireTaskById(Long taskId, User user) {
        PdfImportTask task = taskMapper.selectById(taskId);
        if (task == null) {
            throw new BizException(404, "导入任务不存在");
        }
        checkOwnership(task, user);
        return task;
    }

    /**
     * 归属校验：商家仅可操作本人导入任务（管理员可操作全部）
     *
     * @param task 任务实体
     * @param user 当前用户
     */
    private void checkOwnership(PdfImportTask task, User user) {
        boolean isAdmin = "ADMIN".equals(user.getRole());
        if (!isAdmin && !user.getId().equals(task.getUserId())) {
            throw new BizException(403, "无权操作他人的导入任务");
        }
    }

    /**
     * 分片临时目录（uploadDir/pdf-tmp/{uploadId}）
     *
     * @param uploadId 上传会话ID
     * @return 分片目录
     */
    private File chunkDir(String uploadId) {
        return new File(uploadDir, "pdf-tmp/" + uploadId);
    }

    /**
     * 受控资源库文件（vaultDir/{相对路径}，不做任何静态映射）
     *
     * @param relative 相对路径（如 ebook-src/xxx.pdf）
     * @return 受控文件
     */
    public File vaultFile(String relative) {
        return new File(vaultDir, relative);
    }

    /**
     * 生成随机文件名（防覆盖/防路径猜测）
     *
     * @return 随机名（不含扩展名）
     */
    private String uuidName() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    /**
     * 统计分片目录实际字节和（上传进度依据）
     *
     * @param chunkDir 分片目录
     * @return 已上传字节数
     */
    private long sumChunks(File chunkDir) {
        File[] files = chunkDir.listFiles();
        if (files == null) {
            return 0;
        }
        long total = 0;
        for (File f : files) {
            total += f.length();
        }
        return total;
    }

    /**
     * 递归静默删除目录（取消/合并后清理临时资源，不抛异常）
     *
     * @param dir 待删除目录
     */
    private void deleteDirQuietly(File dir) {
        if (dir == null || !dir.exists()) {
            return;
        }
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                deleteDirQuietly(f);
            }
        }
        try {
            Files.deleteIfExists(dir.toPath());
        } catch (IOException e) {
            log.warn("临时资源清理失败：{}", dir, e);
        }
    }
}
