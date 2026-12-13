package com.bookmarket.controller;

import com.bookmarket.dto.GoodsForm;
import com.bookmarket.entity.User;
import com.bookmarket.exception.BizException;
import com.bookmarket.interceptor.LoginInterceptor;
import com.bookmarket.service.GoodsService;
import com.bookmarket.service.OperateLogService;
import com.bookmarket.service.BookCategoryFacade;
import com.bookmarket.util.PageResult;
import com.bookmarket.util.Result;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 商家后台控制器（商品入库 / 库存管理 / 上下架 / 操作日志 / 图片上传）
 *
 * <p>路由 /merchant/** 已由拦截器做角色鉴权（仅 MERCHANT / ADMIN 可访问），
 * 商品归属校验在 Service 层完成（商家仅可操作本人商品）。</p>
 *
 * @author book-market
 */
@Slf4j
@Controller
@RequiredArgsConstructor
public class MerchantController {

    /** 商品业务层 */
    private final GoodsService goodsService;

    /** 电子书业务层（预览文档上传） */
    private final com.bookmarket.service.EbookService ebookService;

    /** 操作日志业务层 */
    private final OperateLogService operateLogService;

    /** 分类业务门面 */
    private final BookCategoryFacade categoryFacade;

    /** 上传目录（来自 application.properties 的 book.upload-dir） */
    @Value("${book.upload-dir:./uploads}")
    private String uploadDir;

    /** 允许上传的图片扩展名 */
    @Value("${book.upload-extensions:jpg,jpeg,png,gif,webp}")
    private String uploadExtensions;

    /**
     * 商家工作台页面：商品管理列表 + 入库表单 + 操作日志
     *
     * @param session 会话对象
     * @param model   视图模型
     * @return 商家后台视图名
     */
    @GetMapping("/merchant")
    public String merchantPage(HttpSession session, Model model) {
        User user = currentUser(session);
        // 首屏仅注入第一页分页数据（商品量大时 HTML 体积可控，翻页走 /merchant/goods/api/page）
        model.addAttribute("myGoods", goodsService.pageByMerchant(user.getId(), null, 1, 10).getList());
        model.addAttribute("categories", categoryFacade.listAll());
        model.addAttribute("logs", operateLogService.queryPage(null, 1, 10).getList());
        return "merchant";
    }

    /**
     * 商品详情接口（JSON）：编辑商品时回填表单数据
     *
     * @param id      商品ID
     * @param session 会话对象
     * @return 商品详情
     */
    @GetMapping("/merchant/goods/api/{id}")
    @ResponseBody
    public Result<com.bookmarket.entity.BookGoods> goodsDetail(@PathVariable("id") Long id, HttpSession session) {
        currentUser(session);
        return Result.success(goodsService.getDetail(id));
    }

    /**
     * 商品分页列表接口（JSON）：后台管理列表分页浏览 + 关键字筛选
     *
     * <p>服务端 LIMIT 分页，商品数量大幅增长时列表加载性能稳定；
     * 每页条数支持自定义（1~100），筛选结果同样分页展示。</p>
     *
     * @param keyword 检索关键字（书名/作者/出版社，可空）
     * @param page    页码
     * @param pageSize 每页条数
     * @param session 会话对象
     * @return 商品分页结果
     */
    @GetMapping("/merchant/goods/api/page")
    @ResponseBody
    public Result<PageResult<com.bookmarket.entity.BookGoods>> goodsPage(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "pageSize", defaultValue = "10") int pageSize,
            HttpSession session) {
        User user = currentUser(session);
        return Result.success(goodsService.pageByMerchant(user.getId(), keyword, page, pageSize));
    }

    /**
     * 商品保存接口（新增入库 / 修改商品二合一：id 为空则新增）
     *
     * @param form    商品表单（@Valid 触发完整字段校验）
     * @param session 会话对象
     * @return 统一响应（新增返回商品ID）
     */
    @PostMapping("/merchant/goods/save")
    @ResponseBody
    public Result<Map<String, Long>> saveGoods(@Valid @RequestBody GoodsForm form, HttpSession session) {
        User user = currentUser(session);
        if (form.getId() == null) {
            // 新增入库
            Long goodsId = goodsService.create(form, user);
            return Result.success("商品入库成功", Map.of("goodsId", goodsId));
        }
        // 修改商品
        goodsService.update(form, user);
        return Result.success("商品修改成功", Map.of("goodsId", form.getId()));
    }

    /**
     * 更新库存接口（实时库存管理）
     *
     * @param params  参数（id/stock）
     * @param session 会话对象
     * @return 统一响应
     */
    @PostMapping("/merchant/goods/stock")
    @ResponseBody
    public Result<Void> updateStock(@RequestBody Map<String, Integer> params, HttpSession session) {
        Long id = toLong(params.get("id"));
        Integer stock = params.get("stock");
        goodsService.updateStock(id, stock, currentUser(session));
        return Result.success("库存已更新");
    }

    /**
     * 商品上下架接口
     *
     * @param params  参数（id/status）
     * @param session 会话对象
     * @return 统一响应
     */
    @PostMapping("/merchant/goods/status")
    @ResponseBody
    public Result<Void> updateStatus(@RequestBody Map<String, Integer> params, HttpSession session) {
        Long id = toLong(params.get("id"));
        Integer status = params.get("status");
        goodsService.updateStatus(id, status, currentUser(session));
        return Result.success(status != null && status == 1 ? "商品已上架" : "商品已下架");
    }

    /**
     * 删除商品接口（逻辑删除）
     *
     * @param params  参数（id）
     * @param session 会话对象
     * @return 统一响应
     */
    @PostMapping("/merchant/goods/delete")
    @ResponseBody
    public Result<Void> deleteGoods(@RequestBody Map<String, Integer> params, HttpSession session) {
        Long id = toLong(params.get("id"));
        goodsService.delete(id, currentUser(session));
        return Result.success("商品已删除");
    }

    /**
     * 电子书/预览文档上传接口（PDF/TXT，商品级唯一，重复上传即更换）
     *
     * @param goodsId 商品ID
     * @param file    文档文件
     * @param session 会话对象
     * @return 文档资源信息
     */
    @PostMapping("/merchant/ebook/upload")
    @ResponseBody
    public Result<com.bookmarket.entity.EbookFile> uploadEbook(@RequestParam("goodsId") Long goodsId,
                                                               @RequestParam("file") MultipartFile file,
                                                               HttpSession session) {
        User user = currentUser(session);
        return Result.success("预览文档上传成功", ebookService.upload(goodsId, file, user));
    }

    /**
     * 商品封面图片上传接口
     *
     * <p>校验扩展名白名单 + 随机文件名防覆盖，保存到本地 uploads 目录，
     * 返回可访问的 URL（/uploads/xxx.jpg），预留 OSS 对象存储扩展点。</p>
     *
     * @param file 上传文件
     * @return 图片访问地址
     */
    @PostMapping("/merchant/upload")
    @ResponseBody
    public Result<String> upload(@RequestParam("file") MultipartFile file) {
        // 1. 文件非空校验
        if (file == null || file.isEmpty()) {
            throw new BizException(400, "请选择要上传的图片");
        }
        // 2. 扩展名白名单校验（防止恶意文件上传）
        String originalName = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        String ext = originalName.contains(".")
                ? originalName.substring(originalName.lastIndexOf('.') + 1).toLowerCase() : "";
        Set<String> allowed = Set.of(uploadExtensions.split(","));
        if (!allowed.contains(ext)) {
            throw new BizException(400, "仅支持上传图片格式：" + uploadExtensions);
        }
        // 3. 生成随机文件名（UUID，防止覆盖与路径猜测）
        String fileName = UUID.randomUUID().toString().replace("-", "") + "." + ext;
        File dir = new File(uploadDir);
        if (!dir.exists() && !dir.mkdirs()) {
            throw new BizException(500, "上传目录创建失败");
        }
        try {
            file.transferTo(new File(dir, fileName).getAbsoluteFile());
        } catch (IOException e) {
            log.error("文件上传失败：", e);
            throw new BizException(500, "文件上传失败，请重试");
        }
        // 4. 返回可访问 URL（由 WebMvcConfig 的资源映射提供访问能力）
        String url = "/uploads/" + fileName;
        log.info("图片上传成功：url={}", url);
        return Result.success("上传成功", url);
    }

    /**
     * 操作日志分页查询接口（JSON，支持按商品过滤）
     *
     * @param goodsId 商品ID（可为空）
     * @param page    页码
     * @param session 会话对象
     * @return 日志分页结果
     */
    @GetMapping("/merchant/logs/api")
    @ResponseBody
    public Result<PageResult<?>> logs(@RequestParam(value = "goodsId", required = false) Long goodsId,
                                      @RequestParam(value = "page", defaultValue = "1") int page,
                                      HttpSession session) {
        currentUser(session);
        return Result.success(operateLogService.queryPage(goodsId, page, 10));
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
     * Object 安全转 Long
     *
     * @param value 原始值
     * @return Long 值
     */
    private Long toLong(Object value) {
        if (value == null) {
            throw new BizException(400, "参数缺失");
        }
        return Long.valueOf(String.valueOf(value));
    }
}
