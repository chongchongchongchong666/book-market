package com.bookmarket.util;

import com.bookmarket.exception.BizException;
import lombok.Data;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineNode;
import org.apache.pdfbox.rendering.PDFRenderer;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * PDF 解析工具类（基于 Apache PDFBox）
 *
 * <p>职责：PDF 格式合法性校验（损坏 / 加密 / 非标准格式的中文提示）、
 * 元数据解析（书名 / 作者 / 出版社 / 总页数 / 目录结构）、
 * 封面图渲染、以及版权保护用「前 N 页预览文档」生成。
 * 全部方法基于文件级读取（延迟加载流对象），支持大文件（≤500MB）不溢出内存。</p>
 *
 * @author book-market
 */
public final class PdfTools {

    /** PDF 文件头魔数（%PDF-） */
    private static final byte[] PDF_MAGIC = {'%', 'P', 'D', 'F', '-'};

    /** 封面目标宽度（像素，自适应 DPI 计算基准，高清屏 2x 展示足够） */
    private static final float COVER_TARGET_WIDTH_PX = 640f;

    /** 目录解析最大深度（防止畸形 PDF 目录树无限递归） */
    private static final int MAX_TOC_DEPTH = 5;

    /** 目录解析最大条目数（防止超长目录撑爆草稿字段） */
    private static final int MAX_TOC_ITEMS = 100;

    /**
     * 私有构造（工具类禁止实例化）
     */
    private PdfTools() {
    }

    /* ==================== 解析结果载体 ==================== */

    /**
     * PDF 解析结果（元数据 + 目录 + 封面）
     */
    @Data
    public static class PdfMeta {
        /** 书名（PDF 元数据标题，可能为空） */
        private String title;
        /** 作者（PDF 元数据作者，可能为空） */
        private String author;
        /** 出版社（PDF 元数据 Producer/Subject 推断，可能为空） */
        private String publisher;
        /** 总页数 */
        private int totalPages;
        /** 目录结构（扁平化带层级） */
        private List<TocItem> toc;
    }

    /**
     * 目录条目
     */
    @Data
    public static class TocItem {
        /** 目录标题 */
        private String title;
        /** 目标页码（从 1 开始） */
        private int page;
        /** 层级（0=顶级） */
        private int level;

        /**
         * 全参构造
         *
         * @param title 目录标题
         * @param page  目标页码
         * @param level 层级
         */
        public TocItem(String title, int page, int level) {
            this.title = title;
            this.page = page;
            this.level = level;
        }
    }

    /* ==================== 校验与解析 ==================== */

    /**
     * 校验文件头是否为标准 PDF（%PDF- 魔数）
     *
     * <p>非标准 PDF（如改扩展名的 Word/图片）在此拦截，给出中文提示与处理建议。</p>
     *
     * @param file 待校验文件
     */
    public static void checkPdfHeader(File file) {
        byte[] head = new byte[PDF_MAGIC.length];
        try (InputStream in = Files.newInputStream(file.toPath())) {
            int read = in.read(head);
            if (read < PDF_MAGIC.length) {
                throw new BizException(400, "文件内容不完整，不是有效的 PDF 文档：请确认文件未损坏后重新上传");
            }
            for (int i = 0; i < PDF_MAGIC.length; i++) {
                if (head[i] != PDF_MAGIC[i]) {
                    throw new BizException(400,
                            "文件不是标准的 PDF 格式：请用 PDF 阅读器打开确认后重新上传（仅支持 .pdf 文件）");
                }
            }
        } catch (IOException e) {
            throw new BizException(400, "文件读取失败：请确认文件完整后重新上传");
        }
    }

    /**
     * 加载 PDF 并做完整性 / 加密校验（损坏、加密均给出中文提示与处理建议）
     *
     * @param file PDF 文件
     * @return 已打开的文档对象（调用方负责 close）
     */
    public static PDDocument loadValid(File file) {
        checkPdfHeader(file);
        try {
            PDDocument doc = Loader.loadPDF(file);
            // 加密检测：可打开但带权限保护的加密文档同样拒绝，避免预览内容被限制
            if (doc.isEncrypted()) {
                doc.close();
                throw new BizException(400,
                        "PDF 文件已加密：请先用 PDF 编辑工具解除打开密码/权限保护，另存为普通 PDF 后重新上传");
            }
            return doc;
        } catch (InvalidPasswordException e) {
            throw new BizException(400,
                    "PDF 文件已加密：请先用 PDF 编辑工具解除打开密码/权限保护，另存为普通 PDF 后重新上传");
        } catch (IOException e) {
            throw new BizException(400,
                    "PDF 文件已损坏或无法解析：请用 PDF 阅读器打开确认文件完整（必要时重新导出）后再上传");
        }
    }

    /**
     * 解析 PDF 元数据与目录结构
     *
     * @param doc        已打开的文档对象
     * @param coverFile  封面渲染目标文件（PNG，传 null 表示不渲染封面）
     * @return 解析结果（书名/作者/出版社/总页数/目录）
     */
    public static PdfMeta parse(PDDocument doc, File coverFile) {
        PdfMeta meta = new PdfMeta();
        try {
            // 1. 基础元数据（标题/作者），缺失时留空由用户在编辑页补全
            var info = doc.getDocumentInformation();
            meta.setTitle(trimToNull(info.getTitle()));
            meta.setAuthor(trimToNull(info.getAuthor()));
            meta.setPublisher(trimToNull(info.getProducer()));
            // 2. 总页数
            meta.setTotalPages(doc.getNumberOfPages());
            // 3. 目录结构（递归展开，扁平化带层级；页码索引一次建表，O(n) 替代逐条线性查找）
            List<TocItem> toc = new ArrayList<>();
            PDDocumentOutline outline = doc.getDocumentCatalog().getDocumentOutline();
            if (outline != null) {
                Map<org.apache.pdfbox.cos.COSBase, Integer> pageIndex = buildPageIndex(doc);
                collectToc(doc, outline.getFirstChild(), 0, toc, pageIndex);
            }
            meta.setToc(toc);
            // 4. 封面渲染（第 1 页转 PNG）
            if (coverFile != null) {
                renderCover(doc, coverFile);
            }
            return meta;
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException(400,
                    "PDF 内容解析失败：文件结构可能已损坏，请用 PDF 阅读器打开确认后重新上传");
        }
    }

    /**
     * 构建页面对象 -> 页码索引表（一次遍历 O(n)）
     *
     * <p>替代逐条目录 getPages().indexOf 的 O(n²) 线性查找，
     * 大页数 PDF（数千页）目录解析提速显著。</p>
     *
     * @param doc 文档对象
     * @return 页面 COS 对象到页码（1 开始）的映射
     */
    private static Map<org.apache.pdfbox.cos.COSBase, Integer> buildPageIndex(PDDocument doc) {
        Map<org.apache.pdfbox.cos.COSBase, Integer> map = new HashMap<>();
        var pages = doc.getPages();
        for (int i = 0; i < pages.getCount(); i++) {
            map.put(pages.get(i).getCOSObject(), i + 1);
        }
        return map;
    }

    /**
     * 递归收集 PDF 目录条目（带层级，限深限量防畸形数据）
     *
     * @param doc       文档对象（用于解析目标页码）
     * @param node      当前目录节点
     * @param level     当前层级
     * @param out       结果收集器
     * @param pageIndex 页面页码索引表（O(1) 查页码）
     */
    private static void collectToc(PDDocument doc, PDOutlineNode node, int level,
                                   List<TocItem> out, Map<org.apache.pdfbox.cos.COSBase, Integer> pageIndex) {
        PDOutlineItem item = (PDOutlineItem) node;
        while (item != null && out.size() < MAX_TOC_ITEMS) {
            int page = resolvePage(doc, item, pageIndex);
            String title = trimToNull(item.getTitle());
            if (title != null && page > 0) {
                out.add(new TocItem(title, page, level));
            }
            // 子目录递归（限深）
            if (item.getFirstChild() != null && level < MAX_TOC_DEPTH) {
                collectToc(doc, item.getFirstChild(), level + 1, out, pageIndex);
            }
            item = item.getNextSibling();
        }
    }

    /**
     * 解析目录条目对应页码（索引表 O(1) 查表，失败安全返回 -1）
     *
     * @param doc       文档对象
     * @param item      目录条目
     * @param pageIndex 页面页码索引表
     * @return 页码（从 1 开始），解析失败返回 -1
     */
    private static int resolvePage(PDDocument doc, PDOutlineItem item,
                                   Map<org.apache.pdfbox.cos.COSBase, Integer> pageIndex) {
        try {
            var page = item.findDestinationPage(doc);
            if (page == null) {
                return -1;
            }
            return pageIndex.getOrDefault(page.getCOSObject(), -1);
        } catch (Exception e) {
            return -1;
        }
    }

    /**
     * 渲染封面图（第 1 页 -> PNG，自适应 DPI 控制像素上限）
     *
     * <p>按页面物理尺寸动态计算 DPI，将渲染宽度限制在
     * {@link #COVER_TARGET_WIDTH_PX} 像素左右：大幅面页面不再以固定
     * 高 DPI 渲染出巨型位图，渲染耗时与内存占用显著下降。</p>
     *
     * @param doc       文档对象
     * @param coverFile 封面目标文件（PNG）
     */
    private static void renderCover(PDDocument doc, File coverFile) {
        try {
            // 自适应 DPI：目标宽度像素 / 页面宽度(点) * 72，钳制在 [36, 200]
            float pageWidthPt = doc.getPage(0).getCropBox().getWidth();
            float dpi = pageWidthPt > 0 ? COVER_TARGET_WIDTH_PX / pageWidthPt * 72f : 120f;
            dpi = Math.max(36f, Math.min(200f, dpi));
            PDFRenderer renderer = new PDFRenderer(doc);
            BufferedImage image = renderer.renderImageWithDPI(0, dpi);
            File parent = coverFile.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                throw new BizException(500, "封面目录创建失败");
            }
            ImageIO.write(image, "png", coverFile);
        } catch (IOException e) {
            throw new BizException(500, "封面渲染失败：请重试或手动上传封面图片");
        }
    }

    /* ==================== 版权保护：前 N 页预览文档 ==================== */

    /** 在线预览最大页数（版权保护：仅前 20 页可预览） */
    public static final int PREVIEW_MAX_PAGES = 20;

    /**
     * 生成「前 N 页」预览文档（版权保护核心，独立加载源文件版本）
     *
     * <p>适用于未打开源文档的场景；若已有打开的 PDDocument，
     * 优先使用 {@link #buildPreview(PDDocument, File, int)} 复用加载结果，
     * 避免对大文件的二次全量解析。</p>
     *
     * @param src      源 PDF 文件
     * @param dest     预览 PDF 目标文件
     * @param maxPages 最大页数（上限 {@link #PREVIEW_MAX_PAGES}）
     */
    public static void buildPreview(File src, File dest, int maxPages) {
        try (PDDocument source = loadValid(src)) {
            buildPreview(source, dest, maxPages);
        } catch (IOException e) {
            throw new BizException(500, "预览文档生成失败：请重试");
        }
    }

    /**
     * 生成「前 N 页」预览文档（复用已打开文档，避免二次加载大文件）
     *
     * <p>仅复制前 maxPages 页到新文档并落盘，源 PDF 永不对外提供下载。
     * 基于页面级导入，仅写出预览页引用的对象，大文件不会整体驻留内存。</p>
     *
     * @param source   已打开的源文档（调用方负责关闭）
     * @param dest     预览 PDF 目标文件
     * @param maxPages 最大页数（上限 {@link #PREVIEW_MAX_PAGES}）
     */
    public static void buildPreview(PDDocument source, File dest, int maxPages) {
        int limit = Math.min(maxPages, PREVIEW_MAX_PAGES);
        try (PDDocument preview = new PDDocument()) {
            int pages = Math.min(limit, source.getNumberOfPages());
            for (int i = 0; i < pages; i++) {
                // importPage 深拷贝页面引用子树到新文档，避免残留源文档内容
                preview.importPage(source.getPage(i));
            }
            File parent = dest.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                throw new BizException(500, "预览目录创建失败");
            }
            preview.save(dest);
        } catch (IOException e) {
            throw new BizException(500, "预览文档生成失败：请重试");
        }
    }

    /* ==================== 辅助方法 ==================== */

    /**
     * 字符串裁剪并空值归一（去首尾空白，空串转 null）
     *
     * @param value 原始值
     * @return 裁剪后的非空字符串，空值返回 null
     */
    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * 复制文件（合并分片用，FileChannel 零拷贝传输，内核态直接搬运）
     *
     * <p>相比 InputStream.transferTo 的用户态缓冲中转，
     * transferTo 走操作系统文件通道，大文件合并吞吐显著提升。</p>
     *
     * @param src  源文件
     * @param dest 目标文件（追加到末尾）
     * @throws IOException IO 异常
     */
    public static void appendFile(File src, File dest) throws IOException {
        try (FileChannel in = FileChannel.open(src.toPath(), StandardOpenOption.READ);
             FileChannel out = FileChannel.open(dest.toPath(),
                     StandardOpenOption.CREATE, StandardOpenOption.WRITE)) {
            long size = in.size();
            long position = out.size();       // 追加到目标末尾
            out.position(position);
            long transferred = 0;
            while (transferred < size) {
                long sent = in.transferTo(transferred, size - transferred, out);
                if (sent <= 0) {
                    break;
                }
                transferred += sent;
            }
        }
    }
}
