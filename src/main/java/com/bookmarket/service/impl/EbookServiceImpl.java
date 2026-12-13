package com.bookmarket.service.impl;

import com.bookmarket.entity.EbookFile;
import com.bookmarket.entity.User;
import com.bookmarket.exception.BizException;
import com.bookmarket.mapper.EbookFileMapper;
import com.bookmarket.service.EbookService;
import com.bookmarket.service.GoodsService;
import com.bookmarket.service.OperateLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * 电子书/预览文档业务层实现类
 *
 * @author book-market
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EbookServiceImpl implements EbookService {

    /** 电子书资源 Mapper */
    private final EbookFileMapper ebookFileMapper;

    /** 商品业务层（存在性/归属校验复用） */
    private final GoodsService goodsService;

    /** 操作日志服务（上传留痕） */
    private final OperateLogService operateLogService;

    /** 受控资源库目录（预览文档存储，禁止静态映射下载，版权保护） */
    @Value("${book.vault-dir:./data/vault}")
    private String vaultDir;

    /** 允许的文档类型 */
    private static final Set<String> ALLOWED_TYPES = Set.of("PDF", "TXT");

    /**
     * 按商品ID查询预览文档资源
     *
     * @param goodsId 商品ID
     * @return 预览文档（不存在返回 null）
     */
    @Override
    public EbookFile getByGoodsId(Long goodsId) {
        return ebookFileMapper.selectByGoodsId(goodsId);
    }

    /**
     * 上传/更换商品的预览文档
     *
     * @param goodsId  商品ID
     * @param file     上传文件
     * @param operator 操作人
     * @return 预览文档资源
     */
    @Override
    public EbookFile upload(Long goodsId, MultipartFile file, User operator) {
        // 1. 商品存在性 + 归属校验（复用商品服务，商家仅可操作本人商品）
        var goods = goodsService.getDetail(goodsId);
        boolean isAdmin = "ADMIN".equals(operator.getRole());
        if (!isAdmin && !operator.getId().equals(goods.getMerchantId())) {
            throw new BizException(403, "无权操作他人的商品文档");
        }
        // 2. 文件基础校验（非空 / 类型白名单 / 大小限制 20MB）
        if (file == null || file.isEmpty()) {
            throw new BizException(400, "请选择要上传的文档文件");
        }
        String originalName = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        String ext = originalName.contains(".")
                ? originalName.substring(originalName.lastIndexOf('.') + 1).toUpperCase(Locale.ROOT) : "";
        if (!ALLOWED_TYPES.contains(ext)) {
            throw new BizException(400, "仅支持上传 PDF / TXT 格式文档");
        }
        if (file.getSize() > 20L * 1024 * 1024) {
            throw new BizException(400, "文档大小不能超过 20MB");
        }
        // 3. 保存文件到受控资源库（随机文件名防覆盖；不对外静态映射，防止直接下载）
        String fileName = UUID.randomUUID().toString().replace("-", "") + "." + ext.toLowerCase(Locale.ROOT);
        File dir = new File(vaultDir, "ebooks");
        if (!dir.exists() && !dir.mkdirs()) {
            throw new BizException(500, "上传目录创建失败");
        }
        try {
            file.transferTo(new File(dir, fileName).getAbsoluteFile());
        } catch (IOException e) {
            log.error("电子书上传失败：", e);
            throw new BizException(500, "文档上传失败，请重试");
        }
        // 4. 登记/更新资源记录（一商品一文档；vault: 前缀 = 受控输出仅在线预览）
        EbookFile ebook = new EbookFile();
        ebook.setGoodsId(goodsId);
        ebook.setFileName(originalName);
        ebook.setFilePath("vault:ebooks/" + fileName);
        ebook.setFileType(ext);
        ebook.setFileSize(file.getSize() / 1024);
        if (ebookFileMapper.selectByGoodsId(goodsId) != null) {
            ebookFileMapper.update(ebook);
        } else {
            ebookFileMapper.insert(ebook);
        }
        // 5. 操作留痕
        operateLogService.record(operator, goodsId, goods.getName(), "UPDATE",
                "上传预览文档：" + originalName + "（" + ext + "）");
        log.info("预览文档上传成功：goodsId={}, file={}", goodsId, originalName);
        return ebook;
    }
}
