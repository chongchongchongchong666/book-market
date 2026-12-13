package com.bookmarket.service;

import com.bookmarket.dto.GoodsForm;
import com.bookmarket.entity.PdfImportTask;
import com.bookmarket.entity.User;
import com.bookmarket.util.PageResult;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

/**
 * PDF 导入自动上架业务层接口
 *
 * <p>覆盖「上传（分片/断点续传/取消）→ 解析（校验/元数据/封面/目录）
 * → 编辑（草稿实时保存）→ 上架（生成20页预览/可售状态）」全链路，
 * 并提供上传历史、失败重试、二次上架能力。</p>
 *
 * @author book-market
 */
public interface PdfImportService {

    /**
     * 初始化分片上传（断点续传自动恢复）
     *
     * @param fileName 原始文件名
     * @param fileSize 文件大小（字节）
     * @param user     当前商家
     * @return 上传会话信息（uploadId / uploadedSize / chunkSize / totalChunks）
     */
    Map<String, Object> initUpload(String fileName, Long fileSize, User user);

    /**
     * 保存单个分片（幂等：重复上传同一分片自动跳过）
     *
     * @param uploadId 上传会话ID
     * @param index    分片序号（从 0 开始）
     * @param file     分片文件
     * @param user     当前商家
     * @return 上传进度（uploadedSize / progress）
     */
    Map<String, Object> saveChunk(String uploadId, int index, MultipartFile file, User user);

    /**
     * 查询上传进度（断点续传恢复用）
     *
     * @param uploadId 上传会话ID
     * @param user     当前商家
     * @return 进度信息（uploadedSize / fileSize / status）
     */
    Map<String, Object> getProgress(String uploadId, User user);

    /**
     * 完成上传：合并分片 → PDF 格式校验 → 解析元数据/封面/目录
     *
     * @param uploadId 上传会话ID
     * @param user     当前商家
     * @return 解析完成的任务（状态 PARSED）
     */
    PdfImportTask finishUpload(String uploadId, User user);

    /**
     * 取消上传：清理分片临时资源并标记任务取消
     *
     * @param uploadId 上传会话ID
     * @param user     当前商家
     */
    void cancelUpload(String uploadId, User user);

    /**
     * 实时保存商品信息草稿（编辑界面自动保存）
     *
     * @param taskId    任务ID
     * @param draftJson 草稿 JSON
     * @param user      当前商家
     * @return 任务实体
     */
    PdfImportTask saveDraft(Long taskId, String draftJson, User user);

    /**
     * 上架：创建可售商品 + 生成前 20 页在线预览资源（版权保护）
     *
     * @param taskId 任务ID
     * @param form   商品信息表单
     * @param user   当前商家
     * @return 新增商品ID
     */
    Long publish(Long taskId, GoodsForm form, User user);

    /**
     * 分页查询上传/导入历史
     *
     * @param user     当前商家
     * @param page     页码
     * @param pageSize 每页条数
     * @return 分页结果
     */
    PageResult<PdfImportTask> history(User user, int page, int pageSize);

    /**
     * 查询任务详情（编辑回显）
     *
     * @param taskId 任务ID
     * @param user   当前商家
     * @return 任务实体
     */
    PdfImportTask getTask(Long taskId, User user);

    /**
     * 失败任务一键重试（已合并文件重新解析 / 未合并则恢复分片上传）
     *
     * @param taskId 任务ID
     * @param user   当前商家
     * @return 重试结果（status / uploadedSize / task）
     */
    Map<String, Object> retry(Long taskId, User user);

    /**
     * 二次上架：复制已上架任务为新任务（解析结果与草稿沿用，可直接编辑上架）
     *
     * @param taskId 任务ID
     * @param user   当前商家
     * @return 新任务ID
     */
    Long relist(Long taskId, User user);
}
