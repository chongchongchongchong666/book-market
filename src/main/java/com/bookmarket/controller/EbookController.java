package com.bookmarket.controller;

import com.bookmarket.entity.EbookFile;
import com.bookmarket.exception.BizException;
import com.bookmarket.service.EbookService;
import com.bookmarket.service.GoodsService;
import com.bookmarket.util.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.io.File;
import java.net.URI;
import java.nio.file.Path;

/**
 * 图书预览控制器
 *
 * <p>预览页渲染 + 文档信息查询 + 受控预览文件输出。
 * 预览文件经 /ebook/file/{goodsId} 受控接口内联输出（inline），
 * 不提供任何下载入口；源 PDF 存于受控资源库，永不对外暴露（版权保护）。</p>
 *
 * @author book-market
 */
@Controller
@RequiredArgsConstructor
public class EbookController {

    /** 电子书业务层 */
    private final EbookService ebookService;

    /** 商品业务层 */
    private final GoodsService goodsService;

    /** 受控资源库目录（预览文档存储，不做静态映射） */
    @Value("${book.vault-dir:./data/vault}")
    private String vaultDir;

    /**
     * 图书预览页（PDF.js 阅读器）
     *
     * @param goodsId 商品ID
     * @param model   视图模型
     * @return 预览视图名
     */
    @GetMapping("/preview/{goodsId}")
    public String previewPage(@PathVariable("goodsId") Long goodsId, Model model) {
        // 商品与文档信息注入页面（文档不存在时页面展示空态引导）
        model.addAttribute("goods", goodsService.getDetail(goodsId));
        model.addAttribute("ebook", ebookService.getByGoodsId(goodsId));
        return "preview";
    }

    /**
     * 文档信息查询接口（JSON）
     *
     * @param goodsId 商品ID
     * @return 文档资源信息
     */
    @GetMapping("/ebook/api/info")
    @ResponseBody
    public Result<EbookFile> info(@RequestParam("goodsId") Long goodsId) {
        return Result.success(ebookService.getByGoodsId(goodsId));
    }

    /**
     * 受控预览文件输出接口（版权保护核心）
     *
     * <p>vault: 前缀文件从受控资源库流式输出并强制 inline 内联展示
     * （不带 attachment，浏览器无法通过响应头直接另存为下载）；
     * 旧静态资源路径（/pdf/、/uploads/）重定向保持兼容。</p>
     *
     * @param goodsId 商品ID
     * @return 预览文件响应（inline 内联）
     */
    @GetMapping("/ebook/file/{goodsId}")
    public ResponseEntity<Resource> previewFile(@PathVariable("goodsId") Long goodsId) {
        EbookFile ebook = ebookService.getByGoodsId(goodsId);
        if (ebook == null || ebook.getFilePath() == null) {
            throw new BizException(404, "预览文档不存在");
        }
        String path = ebook.getFilePath();
        // 受控资源库文件：流式输出 + 禁止嗅探下载
        if (path.startsWith("vault:")) {
            File file = resolveVaultFile(path.substring("vault:".length()));
            if (!file.exists()) {
                throw new BizException(404, "预览文档不存在或已被清理");
            }
            MediaType type = "TXT".equalsIgnoreCase(ebook.getFileType())
                    ? MediaType.TEXT_PLAIN : MediaType.APPLICATION_PDF;
            return ResponseEntity.ok()
                    // inline 内联展示：响应头不携带附件下载语义
                    .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                    .header("X-Content-Type-Options", "nosniff")
                    .header("Cache-Control", "private, no-store")
                    .contentType(type)
                    .body(new FileSystemResource(file));
        }
        // 兼容旧静态资源（历史演示数据）
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(path)).build();
    }

    /**
     * 解析受控资源库文件并做路径逃逸防护（禁止 ../ 跳出资源库）
     *
     * @param relative 资源库内相对路径
     * @return 受控文件
     */
    private File resolveVaultFile(String relative) {
        Path base = Path.of(vaultDir).toAbsolutePath().normalize();
        Path target = base.resolve(relative).normalize();
        if (!target.startsWith(base)) {
            throw new BizException(403, "非法的文件访问");
        }
        return target.toFile();
    }
}
