package com.bookmarket.service.impl;

import com.bookmarket.entity.PdfImportTask;
import com.bookmarket.exception.BizException;
import com.bookmarket.mapper.PdfImportTaskMapper;
import com.bookmarket.util.PdfTools;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.UUID;

/**
 * PDF 导入解析异步工作器
 *
 * <p>「合并分片 → 格式校验 → 元数据/封面/目录解析」的重负载链路
 * 在后台线程池（pdfParseExecutor）执行，上传完成接口秒级返回；
 * 前端轮询任务状态获取解析结果。解析成功/失败均通过状态机流转
 * （PARSING → PARSED / FAILED），并附分阶段耗时日志便于性能排查。</p>
 *
 * @author book-market
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PdfImportWorker {

    /** PDF 导入任务 Mapper */
    private final PdfImportTaskMapper taskMapper;

    /** 公开上传目录（分片临时文件 / 封面图） */
    @Value("${book.upload-dir:./uploads}")
    private String uploadDir;

    /** 受控资源库目录（合并后的完整源 PDF） */
    @Value("${book.vault-dir:./data/vault}")
    private String vaultDir;

    /** 分片大小（与上传协议一致） */
    private static final long CHUNK_SIZE = PdfImportServiceImpl.CHUNK_SIZE;

    /**
     * 异步执行 PDF 解析（合并 → 校验 → 解析 → 封面）
     *
     * <p>入口幂等：仅处理 PARSING 状态任务；全部异常捕获落库，
     * 不向异步调用方抛出（@Async void 异常无法回传）。</p>
     *
     * @param taskId 任务ID
     */
    @Async("pdfParseExecutor")
    public void processParse(Long taskId) {
        PdfImportTask task = taskMapper.selectById(taskId);
        if (task == null || !PdfImportTask.STATUS_PARSING.equals(task.getStatus())) {
            log.info("异步解析跳过（任务不存在或状态已变更）：taskId={}", taskId);
            return;
        }
        try {
            // 1. 获取源 PDF：首次解析合并分片；重试场景（已合并）直接复用
            File srcFile;
            if (task.getFilePath() != null && vaultFile(task.getFilePath()).exists()) {
                srcFile = vaultFile(task.getFilePath());
                log.info("复用已合并源文件（重试解析）：taskId={}, path={}", taskId, task.getFilePath());
            } else {
                // 流式合并分片到受控资源库（完整源 PDF 永不对外暴露）
                srcFile = mergeChunks(task);
            }
            // 2. 格式校验 + 元数据解析（损坏/加密/非标准 → 中文提示落库）
            parseAndFill(task, srcFile);
            // 3. 状态流转：PARSING -> PARSED（条件更新，任务被取消时放弃流转）
            boolean ok = taskMapper.updateStatusFrom(taskId,
                    PdfImportTask.STATUS_PARSING, PdfImportTask.STATUS_PARSED, null) > 0;
            log.info("异步解析完成：taskId={}, pages={}, title={}, statusCommitted={}",
                    taskId, task.getTotalPages(), task.getTitle(), ok);
        } catch (BizException e) {
            // 校验/解析失败：PARSING -> FAILED 并记录可读的中文原因（支持一键重试）
            taskMapper.updateStatusFrom(taskId, PdfImportTask.STATUS_PARSING, PdfImportTask.STATUS_FAILED, e.getMessage());
            log.warn("异步解析失败：taskId={}, reason={}", taskId, e.getMessage());
        } catch (Exception e) {
            taskMapper.updateStatusFrom(taskId, PdfImportTask.STATUS_PARSING, PdfImportTask.STATUS_FAILED, "解析过程出现异常，请点击一键重试");
            log.error("异步解析异常：taskId={}", taskId, e);
        }
    }

    /**
     * 合并分片为完整 PDF（流式追加，大文件不占内存），并清理分片临时资源
     *
     * @param task 任务实体
     * @return 合并后的源 PDF 文件
     */
    private File mergeChunks(PdfImportTask task) {
        long start = System.currentTimeMillis();
        long totalChunks = (task.getFileSize() + CHUNK_SIZE - 1) / CHUNK_SIZE;
        File chunkDir = chunkDir(task.getUploadId());
        // 合并目标：受控资源库 ebook-src 目录（无静态映射，物理不可下载）
        String srcName = "ebook-src/" + UUID.randomUUID().toString().replace("-", "") + ".pdf";
        File srcFile = vaultFile(srcName);
        try {
            File parent = srcFile.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                throw new BizException(500, "资源库目录创建失败");
            }
            Files.deleteIfExists(srcFile.toPath());
            for (int i = 0; i < totalChunks; i++) {
                File chunk = new File(chunkDir, "chunk_" + i);
                if (!chunk.exists()) {
                    throw new BizException(400, "上传分片不完整（缺少第 " + (i + 1) + " 片），请重新上传");
                }
                PdfTools.appendFile(chunk, srcFile);
            }
        } catch (IOException e) {
            log.error("分片合并失败：taskId={}", task.getId(), e);
            throw new BizException(500, "文件合并失败，请重试");
        } finally {
            // 合并后清理分片临时资源（无论成败）
            deleteDirQuietly(chunkDir);
        }
        task.setFilePath(srcName);
        taskMapper.updateParseResult(task);
        log.info("分片合并完成：taskId={}, size={}KB, 耗时={}ms",
                task.getId(), srcFile.length() / 1024, System.currentTimeMillis() - start);
        return srcFile;
    }

    /**
     * 校验并解析 PDF（元数据/目录/封面），并顺手生成前 20 页预览文档
     *
     * <p>性能优化：封面/目录/预览全部在同一次文档加载生命周期内完成，
     * 避免上架时对大文件的二次全量解析（原方案解析一次 + 预览再加载一次）。</p>
     *
     * @param task    任务实体
     * @param srcFile 源 PDF 文件
     */
    private void parseAndFill(PdfImportTask task, File srcFile) {
        long start = System.currentTimeMillis();
        File coverFile = coverFile();
        // 预览文档（版权保护：仅前 20 页）：解析阶段预生成，上架秒级复用
        String previewName = "ebook-preview/" + UUID.randomUUID().toString().replace("-", "") + ".pdf";
        File previewFile = vaultFile(previewName);
        PdfTools.PdfMeta meta;
        try (org.apache.pdfbox.pdmodel.PDDocument doc = PdfTools.loadValid(srcFile)) {
            long loaded = System.currentTimeMillis();
            log.info("PDF 加载完成：taskId={}, 页数={}, 耗时={}ms", task.getId(), doc.getNumberOfPages(), loaded - start);
            // 元数据/目录/封面解析
            meta = PdfTools.parse(doc, coverFile);
            // 复用已打开文档生成 20 页预览（免二次加载，大文件提速核心）
            PdfTools.buildPreview(doc, previewFile, PdfTools.PREVIEW_MAX_PAGES);
            task.setPreviewPath(previewName);
            log.info("PDF 解析+预览生成完成：taskId={}, 元数据/目录/封面/预览耗时={}ms",
                    task.getId(), System.currentTimeMillis() - loaded);
        } catch (IOException e) {
            throw new BizException(500, "PDF 文档读取失败，请重试");
        }
        // 回填解析结果（书名/作者/出版社/页数/目录/封面）
        task.setTitle(meta.getTitle());
        task.setAuthor(meta.getAuthor());
        task.setPublisher(meta.getPublisher());
        task.setTotalPages(meta.getTotalPages());
        task.setTocJson(toTocJson(meta.getToc()));
        task.setCoverPath("/uploads/covers/" + coverFile.getName());
        taskMapper.updateParseResult(task);
    }

    /* ==================== 私有辅助方法 ==================== */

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
     * @param relative 相对路径
     * @return 受控文件
     */
    private File vaultFile(String relative) {
        return new File(vaultDir, relative);
    }

    /**
     * 生成封面渲染目标文件（公开 uploads/covers/ 目录）
     *
     * @return 封面 PNG 文件
     */
    private File coverFile() {
        File dir = new File(uploadDir, "covers");
        if (!dir.exists() && !dir.mkdirs()) {
            throw new BizException(500, "封面目录创建失败");
        }
        return new File(dir, UUID.randomUUID().toString().replace("-", "") + ".png");
    }

    /**
     * 递归静默删除目录（合并后清理分片临时资源，不抛异常）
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

    /**
     * 目录列表序列化为紧凑 JSON（结构固定，不引入额外依赖）
     *
     * @param toc 目录条目列表
     * @return JSON 字符串
     */
    private String toTocJson(List<PdfTools.TocItem> toc) {
        if (toc == null || toc.isEmpty()) {
            return "[]";
        }
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < toc.size(); i++) {
            PdfTools.TocItem item = toc.get(i);
            if (i > 0) {
                sb.append(',');
            }
            sb.append("{\"title\":\"").append(escapeJson(item.getTitle()))
                    .append("\",\"page\":").append(item.getPage())
                    .append(",\"level\":").append(item.getLevel()).append('}');
        }
        return sb.append(']').toString();
    }

    /**
     * JSON 字符串转义（标题中的引号/换行/反斜杠安全输出）
     *
     * @param value 原始字符串
     * @return 转义后的字符串
     */
    private String escapeJson(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\r", "\\r")
                .replace("\n", "\\n")
                .replace("\t", "\\t");
    }
}
