package com.bookmarket.controller;

import com.bookmarket.dto.PdfPublishForm;
import com.bookmarket.entity.PdfImportTask;
import com.bookmarket.entity.User;
import com.bookmarket.exception.BizException;
import com.bookmarket.interceptor.LoginInterceptor;
import com.bookmarket.service.BookCategoryFacade;
import com.bookmarket.service.PdfImportService;
import com.bookmarket.util.PageResult;
import com.bookmarket.util.Result;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

/**
 * PDF 导入自动上架控制器
 *
 * <p>提供导入向导页面与全链路接口：分片上传（断点续传/取消）、
 * 解析、草稿实时保存、上架、上传历史、失败重试、二次上架。
 * 路由 /merchant/import/** 由拦截器统一鉴权（仅 MERCHANT / ADMIN 可访问）。</p>
 *
 * @author book-market
 */
@Slf4j
@Controller
@RequiredArgsConstructor
public class PdfImportController {

    /** PDF 导入业务层 */
    private final PdfImportService pdfImportService;

    /** 分类业务门面（编辑表单分类下拉） */
    private final BookCategoryFacade categoryFacade;

    /**
     * PDF 导入向导页面（上传 → 解析 → 编辑 → 上架 四步引导）
     *
     * @param session 会话对象
     * @param model   视图模型
     * @return 导入向导视图名
     */
    @GetMapping("/merchant/import")
    public String importPage(HttpSession session, Model model) {
        currentUser(session);
        model.addAttribute("categories", categoryFacade.listAll());
        return "import";
    }

    /* ==================== 分片上传接口 ==================== */

    /**
     * 初始化分片上传（同名同大小未完成任务自动断点续传）
     *
     * @param params  参数（fileName/fileSize）
     * @param session 会话对象
     * @return 上传会话信息（uploadId/已传字节/分片规格）
     */
    @PostMapping("/merchant/import/upload/init")
    @ResponseBody
    public Result<Map<String, Object>> initUpload(@RequestBody Map<String, Object> params, HttpSession session) {
        User user = currentUser(session);
        String fileName = String.valueOf(params.getOrDefault("fileName", ""));
        Long fileSize = toLong(params.get("fileSize"));
        return Result.success("上传会话已创建", pdfImportService.initUpload(fileName, fileSize, user));
    }

    /**
     * 上传单个分片（2MB 一片，幂等可重试）
     *
     * @param uploadId 上传会话ID
     * @param index    分片序号
     * @param file     分片文件
     * @param session  会话对象
     * @return 上传进度（已传字节/百分比）
     */
    @PostMapping("/merchant/import/upload/chunk")
    @ResponseBody
    public Result<Map<String, Object>> uploadChunk(@RequestParam("uploadId") String uploadId,
                                                   @RequestParam("index") int index,
                                                   @RequestParam("file") MultipartFile file,
                                                   HttpSession session) {
        User user = currentUser(session);
        return Result.success(pdfImportService.saveChunk(uploadId, index, file, user));
    }

    /**
     * 查询上传进度（断点续传恢复用）
     *
     * @param uploadId 上传会话ID
     * @param session  会话对象
     * @return 进度信息
     */
    @GetMapping("/merchant/import/upload/progress")
    @ResponseBody
    public Result<Map<String, Object>> uploadProgress(@RequestParam("uploadId") String uploadId,
                                                      HttpSession session) {
        User user = currentUser(session);
        return Result.success(pdfImportService.getProgress(uploadId, user));
    }

    /**
     * 完成上传：合并校验秒回 + 后台异步解析（前端轮询任务状态获取解析结果）
     *
     * @param params  参数（uploadId）
     * @param session 会话对象
     * @return 解析中的任务（状态 PARSING，PARSED/FAILED 经任务详情接口轮询获取）
     */
    @PostMapping("/merchant/import/upload/finish")
    @ResponseBody
    public Result<PdfImportTask> finishUpload(@RequestBody Map<String, String> params, HttpSession session) {
        User user = currentUser(session);
        return Result.success("解析任务已提交，正在后台解析书籍信息", pdfImportService.finishUpload(params.get("uploadId"), user));
    }

    /**
     * 取消上传：二次确认后清理临时资源
     *
     * @param params  参数（uploadId）
     * @param session 会话对象
     * @return 统一响应
     */
    @PostMapping("/merchant/import/upload/cancel")
    @ResponseBody
    public Result<Void> cancelUpload(@RequestBody Map<String, String> params, HttpSession session) {
        User user = currentUser(session);
        pdfImportService.cancelUpload(params.get("uploadId"), user);
        return Result.success("上传已取消，临时资源已清理");
    }

    /* ==================== 草稿与上架接口 ==================== */

    /**
     * 商品信息草稿实时保存（编辑界面防抖自动提交）
     *
     * @param params  参数（taskId/draftJson）
     * @param session 会话对象
     * @return 统一响应
     */
    @PostMapping("/merchant/import/draft")
    @ResponseBody
    public Result<Void> saveDraft(@RequestBody Map<String, String> params, HttpSession session) {
        User user = currentUser(session);
        Long taskId = toLong(params.get("taskId"));
        pdfImportService.saveDraft(taskId, params.get("draftJson"), user);
        return Result.success("草稿已自动保存");
    }

    /**
     * 上架接口：创建可售商品 + 生成前 20 页在线预览（版权保护）
     *
     * @param form    上架表单（任务ID + 全量商品信息，@Valid 双重校验）
     * @param session 会话对象
     * @return 新增商品ID
     */
    @PostMapping("/merchant/import/publish")
    @ResponseBody
    public Result<Map<String, Long>> publish(@Valid @RequestBody PdfPublishForm form, HttpSession session) {
        User user = currentUser(session);
        Long goodsId = pdfImportService.publish(form.getTaskId(), form.getGoods(), user);
        return Result.success("上架成功，商品已全平台可售", Map.of("goodsId", goodsId));
    }

    /* ==================== 历史 / 重试 / 二次上架接口 ==================== */

    /**
     * 上传历史分页查询
     *
     * @param page    页码
     * @param session 会话对象
     * @return 历史分页结果
     */
    @GetMapping("/merchant/import/history")
    @ResponseBody
    public Result<PageResult<PdfImportTask>> history(@RequestParam(value = "page", defaultValue = "1") int page,
                                                     HttpSession session) {
        User user = currentUser(session);
        return Result.success(pdfImportService.history(user, page, 10));
    }

    /**
     * 任务详情查询（编辑回显）
     *
     * @param taskId  任务ID
     * @param session 会话对象
     * @return 任务实体
     */
    @GetMapping("/merchant/import/task/{taskId}")
    @ResponseBody
    public Result<PdfImportTask> taskDetail(@PathVariable("taskId") Long taskId, HttpSession session) {
        User user = currentUser(session);
        return Result.success(pdfImportService.getTask(taskId, user));
    }

    /**
     * 失败任务一键重试（恢复分片上传或重新解析）
     *
     * @param params  参数（taskId）
     * @param session 会话对象
     * @return 重试结果
     */
    @PostMapping("/merchant/import/retry")
    @ResponseBody
    public Result<Map<String, Object>> retry(@RequestBody Map<String, Object> params, HttpSession session) {
        User user = currentUser(session);
        Long taskId = toLong(params.get("taskId"));
        return Result.success("重试已开始", pdfImportService.retry(taskId, user));
    }

    /**
     * 二次上架：已导入书籍复制为新任务重新走编辑上架流程
     *
     * @param params  参数（taskId）
     * @param session 会话对象
     * @return 新任务ID
     */
    @PostMapping("/merchant/import/relist")
    @ResponseBody
    public Result<Map<String, Long>> relist(@RequestBody Map<String, Object> params, HttpSession session) {
        User user = currentUser(session);
        Long taskId = toLong(params.get("taskId"));
        Long newTaskId = pdfImportService.relist(taskId, user);
        return Result.success("已创建二次上架任务，请确认商品信息后上架", Map.of("taskId", newTaskId));
    }

    /* ==================== 私有辅助方法 ==================== */

    /**
     * 从 Session 获取当前登录用户
     *
     * @param session 会话对象
     * @return 当前用户
     */
    private User currentUser(HttpSession session) {
        User user = (User) session.getAttribute(LoginInterceptor.SESSION_USER_KEY);
        if (user == null) {
            throw new BizException(401, "请先登录");
        }
        return user;
    }

    /**
     * Object 安全转 Long（非法值返回 400，避免 NumberFormatException 落到 500）
     *
     * @param value 原始值
     * @return Long 值
     */
    private Long toLong(Object value) {
        if (value == null || String.valueOf(value).isBlank()) {
            throw new BizException(400, "参数缺失");
        }
        try {
            return Long.valueOf(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            throw new BizException(400, "参数格式错误");
        }
    }
}
