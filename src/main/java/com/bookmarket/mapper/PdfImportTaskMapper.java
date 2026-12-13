package com.bookmarket.mapper;

import com.bookmarket.entity.PdfImportTask;
import org.apache.ibatis.annotations.*;

import java.util.List;

/**
 * PDF 导入任务 Mapper（DAO 层）
 *
 * <p>维护导入任务全生命周期：分片进度、解析结果、草稿、上架关联，
 * 并支撑上传历史列表与断点续传恢复查询。</p>
 *
 * @author book-market
 */
@Mapper
public interface PdfImportTaskMapper {

    /**
     * 新增导入任务（初始化分片上传会话 / 二次上架复制任务）
     *
     * @param task 任务实体（二次上架复制时携带解析结果与草稿）
     * @return 影响行数
     */
    @Insert("INSERT INTO pdf_import_task(upload_id, user_id, file_name, file_size, uploaded_size, status, " +
            "file_path, title, author, publisher, total_pages, toc_json, cover_path, preview_path, draft_json) " +
            "VALUES(#{uploadId}, #{userId}, #{fileName}, #{fileSize}, #{uploadedSize}, #{status}, " +
            "#{filePath}, #{title}, #{author}, #{publisher}, #{totalPages}, #{tocJson}, #{coverPath}, #{previewPath}, #{draftJson})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(PdfImportTask task);

    /**
     * 按上传会话ID查询任务
     *
     * @param uploadId 上传会话ID
     * @return 任务实体（不存在返回 null）
     */
    @Select("SELECT * FROM pdf_import_task WHERE upload_id = #{uploadId}")
    PdfImportTask selectByUploadId(@Param("uploadId") String uploadId);

    /**
     * 按任务ID查询
     *
     * @param id 任务ID
     * @return 任务实体（不存在返回 null）
     */
    @Select("SELECT * FROM pdf_import_task WHERE id = #{id}")
    PdfImportTask selectById(@Param("id") Long id);

    /**
     * 断点续传恢复查询：同一用户同名同大小的未完成上传任务
     *
     * @param userId   导入人ID
     * @param fileName 文件名
     * @param fileSize 文件大小
     * @return 可续传任务（不存在返回 null）
     */
    @Select("SELECT * FROM pdf_import_task WHERE user_id = #{userId} AND file_name = #{fileName} " +
            "AND file_size = #{fileSize} AND status = 'UPLOADING' ORDER BY id DESC LIMIT 1")
    PdfImportTask selectResumable(@Param("userId") Long userId, @Param("fileName") String fileName,
                                  @Param("fileSize") Long fileSize);

    /**
     * 更新已上传字节数（分片上传进度）
     *
     * @param uploadId     上传会话ID
     * @param uploadedSize 已上传字节数
     * @return 影响行数
     */
    @Update("UPDATE pdf_import_task SET uploaded_size = #{uploadedSize}, update_time = CURRENT_TIMESTAMP " +
            "WHERE upload_id = #{uploadId}")
    int updateUploadedSize(@Param("uploadId") String uploadId, @Param("uploadedSize") Long uploadedSize);

    /**
     * 更新任务状态与失败原因
     *
     * @param id       任务ID
     * @param status   目标状态
     * @param errorMsg 失败原因（中文提示，成功时传 null）
     * @return 影响行数
     */
    @Update("UPDATE pdf_import_task SET status = #{status}, error_msg = #{errorMsg}, " +
            "update_time = CURRENT_TIMESTAMP WHERE id = #{id}")
    int updateStatus(@Param("id") Long id, @Param("status") String status, @Param("errorMsg") String errorMsg);

    /**
     * 条件状态流转（异步解析落库用，防与取消操作竞态）
     *
     * <p>仅当前状态为 fromStatus 时才流转到 toStatus；
     * 影响行数为 0 表示状态已被其他操作（如取消）变更，调用方应放弃落库。</p>
     *
     * @param id        任务ID
     * @param fromStatus 前置状态
     * @param toStatus   目标状态
     * @param errorMsg   失败原因（成功时传 null）
     * @return 影响行数（0=状态已变更）
     */
    @Update("UPDATE pdf_import_task SET status = #{toStatus}, error_msg = #{errorMsg}, " +
            "update_time = CURRENT_TIMESTAMP WHERE id = #{id} AND status = #{fromStatus}")
    int updateStatusFrom(@Param("id") Long id, @Param("fromStatus") String fromStatus,
                         @Param("toStatus") String toStatus, @Param("errorMsg") String errorMsg);

    /**
     * 更新 PDF 解析结果（文件路径 + 元数据 + 目录 + 封面）
     *
     * @param task 任务实体（携带解析结果字段）
     * @return 影响行数
     */
    @Update("UPDATE pdf_import_task SET file_path = #{filePath}, title = #{title}, author = #{author}, " +
            "publisher = #{publisher}, total_pages = #{totalPages}, toc_json = #{tocJson}, " +
            "cover_path = #{coverPath}, preview_path = #{previewPath}, update_time = CURRENT_TIMESTAMP WHERE id = #{id}")
    int updateParseResult(PdfImportTask task);

    /**
     * 保存商品信息草稿（编辑界面实时保存）
     *
     * @param id        任务ID
     * @param draftJson 草稿 JSON
     * @return 影响行数
     */
    @Update("UPDATE pdf_import_task SET draft_json = #{draftJson}, update_time = CURRENT_TIMESTAMP " +
            "WHERE id = #{id}")
    int updateDraft(@Param("id") Long id, @Param("draftJson") String draftJson);

    /**
     * 关联上架成功的商品ID
     *
     * @param id      任务ID
     * @param goodsId 商品ID
     * @return 影响行数
     */
    @Update("UPDATE pdf_import_task SET goods_id = #{goodsId}, update_time = CURRENT_TIMESTAMP WHERE id = #{id}")
    int updateGoodsId(@Param("id") Long id, @Param("goodsId") Long goodsId);

    /**
     * 统计导入人任务总数（历史列表分页）
     *
     * @param userId 导入人ID
     * @return 任务总数
     */
    @Select("SELECT COUNT(*) FROM pdf_import_task WHERE user_id = #{userId}")
    long countByUser(@Param("userId") Long userId);

    /**
     * 统计导入人未清理任务的源文件字节总量（单用户磁盘配额校验）
     *
     * <p>仅统计仍在占用磁盘的任务状态（上传中/解析中/已解析/已上架），
     * 已取消/失败任务不计入配额。</p>
     *
     * @param userId 导入人ID
     * @return 占用字节数
     */
    @Select("SELECT COALESCE(SUM(file_size), 0) FROM pdf_import_task WHERE user_id = #{userId} " +
            "AND status IN ('UPLOADING','PARSING','PARSED','LISTED')")
    long sumActiveFileSizeByUser(@Param("userId") Long userId);

    /**
     * 分页查询导入历史（按创建时间倒序）
     *
     * @param userId 导入人ID
     * @param offset 偏移量
     * @param limit  每页条数
     * @return 任务列表
     */
    @Select("SELECT * FROM pdf_import_task WHERE user_id = #{userId} " +
            "ORDER BY create_time DESC, id DESC LIMIT #{offset}, #{limit}")
    List<PdfImportTask> selectPageByUser(@Param("userId") Long userId,
                                         @Param("offset") int offset, @Param("limit") int limit);

    /**
     * 删除任务（取消导入时清理记录，临时文件由 Service 层同步清理）
     *
     * @param id 任务ID
     * @return 影响行数
     */
    @Delete("DELETE FROM pdf_import_task WHERE id = #{id}")
    int deleteById(@Param("id") Long id);
}
