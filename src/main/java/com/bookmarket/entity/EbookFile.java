package com.bookmarket.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 电子书/预览文档资源实体类（对应数据表 ebook_file）
 *
 * <p>图书预览功能：一个商品对应一份可预览文档（PDF/TXT），
 * 与商品一对一关联，支持商家上传更换。</p>
 *
 * @author book-market
 */
@Data
public class EbookFile {

    /** 资源ID（主键自增） */
    private Long id;

    /** 关联商品ID（唯一） */
    private Long goodsId;

    /** 文件显示名称 */
    private String fileName;

    /** 文件存储路径（相对路径） */
    private String filePath;

    /** 文件类型：PDF / TXT */
    private String fileType;

    /** 文件大小（KB） */
    private Long fileSize;

    /** 上传时间 */
    private LocalDateTime createTime;
}
