package com.bookmarket.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * PDF 导入任务实体类（对应数据表 pdf_import_task）
 *
 * <p>承载「PDF 导入自动上架」全流程状态机：
 * UPLOADING（分片上传中）→ PARSING（解析中）→ PARSED（解析完成，待编辑）
 * → LISTED（已上架）；异常流转为 FAILED（可一键重试）/ CANCELLED（已取消清理）。
 * 同时作为上传历史记录的数据载体。</p>
 *
 * @author book-market
 */
@Data
public class PdfImportTask {

    /* ==================== 任务状态常量 ==================== */

    /** 状态：分片上传中 */
    public static final String STATUS_UPLOADING = "UPLOADING";

    /** 状态：PDF 解析中 */
    public static final String STATUS_PARSING = "PARSING";

    /** 状态：解析完成（待编辑上架） */
    public static final String STATUS_PARSED = "PARSED";

    /** 状态：已上架（生成商品与预览资源） */
    public static final String STATUS_LISTED = "LISTED";

    /** 状态：失败（可一键重试） */
    public static final String STATUS_FAILED = "FAILED";

    /** 状态：已取消（临时资源已清理） */
    public static final String STATUS_CANCELLED = "CANCELLED";

    /* ==================== 持久化字段 ==================== */

    /** 任务ID（主键自增） */
    private Long id;

    /** 分片上传会话ID（断点续传标识，唯一） */
    private String uploadId;

    /** 导入人（商家）ID */
    private Long userId;

    /** 原始文件名 */
    private String fileName;

    /** 文件大小（字节） */
    private Long fileSize;

    /** 已上传字节数（断点续传进度） */
    private Long uploadedSize;

    /** 任务状态：UPLOADING/PARSING/PARSED/LISTED/FAILED/CANCELLED */
    private String status;

    /** 失败原因（面向用户的中文提示 + 处理建议） */
    private String errorMsg;

    /** 合并后的完整 PDF 存储路径 */
    private String filePath;

    /** 解析出的书名 */
    private String title;

    /** 解析出的作者 */
    private String author;

    /** 解析出的出版社 */
    private String publisher;

    /** PDF 总页数 */
    private Integer totalPages;

    /** 目录结构 JSON（[{title,page,level}]） */
    private String tocJson;

    /** 提取的封面图路径 */
    private String coverPath;

    /** 解析阶段预生成的前 20 页预览文档路径（上架秒级复用，性能优化） */
    private String previewPath;

    /** 商品信息草稿 JSON（编辑界面实时保存） */
    private String draftJson;

    /** 上架成功后关联的商品ID */
    private Long goodsId;

    /** 创建时间 */
    private LocalDateTime createTime;

    /** 更新时间 */
    private LocalDateTime updateTime;

    /**
     * 获取状态中文名（页面展示用，不参与持久化）
     *
     * @return 状态中文名
     */
    public String getStatusName() {
        if (status == null) {
            return "未知";
        }
        return switch (status) {
            case STATUS_UPLOADING -> "上传中";
            case STATUS_PARSING -> "解析中";
            case STATUS_PARSED -> "待上架";
            case STATUS_LISTED -> "已上架";
            case STATUS_FAILED -> "导入失败";
            case STATUS_CANCELLED -> "已取消";
            default -> "未知";
        };
    }
}
