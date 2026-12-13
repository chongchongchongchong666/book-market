package com.bookmarket.service;

import com.bookmarket.util.PdfTools;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * PDF 解析性能基准测试（优化前后对比）
 *
 * <p>默认不参与常规测试（类名不匹配 surefire 的 *Test 模式），
 * 手动执行：{@code mvn test -Dtest=PdfPerfBenchmark}</p>
 *
 * <p>对比三个核心场景：① 分片合并（流式复制 vs FileChannel 零拷贝）
 * ② 解析链路（二次加载 vs 单次加载生成预览）③ 封面渲染（固定 DPI120 vs 自适应 DPI），
 * 输出可量化的耗时/内存对比数据。</p>
 *
 * @author book-market
 */
class PdfPerfBenchmark {

    /** 基准大 PDF 页数（含噪声图，约 30MB） */
    private static final int BENCH_PAGES = 300;

    /** 基准输出目录 */
    private static final Path BENCH_DIR = Paths.get("target/benchmark");

    /**
     * 基准主入口：生成大 PDF -> 三组对比 -> 输出数据表
     */
    @Test
    void benchmark() throws Exception {
        Files.createDirectories(BENCH_DIR);
        File bigPdf = BENCH_DIR.resolve("bench-big.pdf").toFile();
        long t0 = System.currentTimeMillis();
        generateBigPdf(bigPdf, BENCH_PAGES);
        System.out.println("== 基准文件就绪：" + bigPdf.length() / 1024 + "KB / " + BENCH_PAGES
                + " 页（生成耗时 " + (System.currentTimeMillis() - t0) + "ms）==");

        benchMerge(bigPdf);
        benchParsePipeline(bigPdf);
        benchCover(bigPdf);
    }

    /**
     * 对比 ①：分片合并 —— 旧流式复制 vs 新 FileChannel 零拷贝
     */
    private void benchMerge(File bigPdf) throws IOException {
        // 拆成 2MB 分片
        byte[] all = Files.readAllBytes(bigPdf.toPath());
        int chunkSize = 2 * 1024 * 1024;
        int chunkCount = (all.length + chunkSize - 1) / chunkSize;
        File[] chunks = new File[chunkCount];
        for (int i = 0; i < chunkCount; i++) {
            int from = i * chunkSize;
            int to = Math.min(all.length, from + chunkSize);
            chunks[i] = BENCH_DIR.resolve("chunk_" + i).toFile();
            Files.write(chunks[i].toPath(), java.util.Arrays.copyOfRange(all, from, to));
        }
        // 旧：InputStream.transferTo（用户态缓冲中转）
        File oldOut = BENCH_DIR.resolve("merge-old.pdf").toFile();
        Files.deleteIfExists(oldOut.toPath());
        long start = System.currentTimeMillis();
        for (File chunk : chunks) {
            try (InputStream in = Files.newInputStream(chunk.toPath());
                 OutputStream out = Files.newOutputStream(oldOut.toPath(),
                         java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND)) {
                in.transferTo(out);
            }
        }
        long oldMs = System.currentTimeMillis() - start;
        // 新：FileChannel.transferTo（内核态零拷贝）
        File newOut = BENCH_DIR.resolve("merge-new.pdf").toFile();
        Files.deleteIfExists(newOut.toPath());
        start = System.currentTimeMillis();
        for (File chunk : chunks) {
            PdfTools.appendFile(chunk, newOut);
        }
        long newMs = System.currentTimeMillis() - start;

        System.out.println("\n== 对比①：分片合并（" + chunkCount + " 片 / "
                + (all.length / 1024 / 1024) + "MB）==");
        System.out.printf("旧 InputStream.transferTo : %d ms%n", oldMs);
        System.out.printf("新 FileChannel 零拷贝     : %d ms  （提升 %.1f%%）%n",
                newMs, oldMs > 0 ? (oldMs - newMs) * 100.0 / oldMs : 0);
        assertTrue(newOut.length() == oldOut.length(), "两种方式合并结果应一致");
    }

    /**
     * 对比 ②：解析链路 —— 旧（二次加载）vs 新（单次加载生成预览）
     */
    private void benchParsePipeline(File bigPdf) throws IOException {
        // 旧链路：load#1 解析+封面(DPI120) -> close -> load#2 生成预览
        long heapBefore = usedHeap();
        long start = System.currentTimeMillis();
        File oldCover = BENCH_DIR.resolve("cover-old.png").toFile();
        try (PDDocument doc = PdfTools.loadValid(bigPdf)) {
            PdfTools.parse(doc, oldCover);                       // 元数据/目录/封面
            new PDFRenderer(doc).renderImageWithDPI(0, 120);     // 旧固定 DPI 渲染（模拟旧封面耗时）
        }
        PdfTools.buildPreview(bigPdf, BENCH_DIR.resolve("preview-old.pdf").toFile(),
                PdfTools.PREVIEW_MAX_PAGES);                     // 旧方案：重新加载大文件生成预览
        long oldMs = System.currentTimeMillis() - start;
        long oldHeap = usedHeap() - heapBefore;

        // 新链路：load#1 一次加载内完成解析+自适应封面+预览生成
        heapBefore = usedHeap();
        start = System.currentTimeMillis();
        File newCover = BENCH_DIR.resolve("cover-new.png").toFile();
        try (PDDocument doc = PdfTools.loadValid(bigPdf)) {
            PdfTools.parse(doc, newCover);                       // 元数据/目录/自适应封面
            PdfTools.buildPreview(doc, BENCH_DIR.resolve("preview-new.pdf").toFile(),
                    PdfTools.PREVIEW_MAX_PAGES);                 // 复用已加载文档生成预览
        }
        long newMs = System.currentTimeMillis() - start;
        long newHeap = usedHeap() - heapBefore;

        System.out.println("\n== 对比②：解析链路端到端（" + BENCH_PAGES + " 页大 PDF）==");
        System.out.printf("旧链路（二次加载+DPI120）  : %d ms  封面 %dKB%n", oldMs, oldCover.length() / 1024);
        System.out.printf("新链路（单次加载+自适应）  : %d ms  封面 %dKB （提速 %.1f%%）%n",
                newMs, newCover.length() / 1024, (oldMs - newMs) * 100.0 / oldMs);
        System.out.printf("堆内存增量（粗测）        : 旧 %dKB / 新 %dKB%n", oldHeap / 1024, newHeap / 1024);
    }

    /**
     * 对比 ③：封面渲染 —— 固定 DPI120 vs 自适应 DPI（目标宽 640px）
     */
    private void benchCover(File bigPdf) throws IOException {
        try (PDDocument doc = PdfTools.loadValid(bigPdf)) {
            PDFRenderer renderer = new PDFRenderer(doc);
            // 旧：固定 120 DPI
            long start = System.currentTimeMillis();
            BufferedImage oldImg = renderer.renderImageWithDPI(0, 120);
            long oldMs = System.currentTimeMillis() - start;
            // 新：自适应（与 PdfTools.renderCover 相同算法）
            float pageWidthPt = doc.getPage(0).getCropBox().getWidth();
            float dpi = Math.max(36f, Math.min(200f, 640f / pageWidthPt * 72f));
            start = System.currentTimeMillis();
            BufferedImage newImg = renderer.renderImageWithDPI(0, dpi);
            long newMs = System.currentTimeMillis() - start;

            System.out.println("\n== 对比③：封面渲染（A4 首页）==");
            System.out.printf("旧固定 120DPI : %d ms（位图 %dx%d）%n", oldMs, oldImg.getWidth(), oldImg.getHeight());
            System.out.printf("新自适应 DPI  : %d ms（位图 %dx%d，提速 %.1f%%）%n",
                    newMs, newImg.getWidth(), newImg.getHeight(),
                    oldMs > 0 ? (oldMs - newMs) * 100.0 / oldMs : 0);
        }
    }

    /* ==================== 辅助方法 ==================== */

    /**
     * 生成大体积基准 PDF：每页嵌入噪声 PNG（不可压缩 -> 文件大）+ 文本
     *
     * @param target 目标文件
     * @param pages  页数
     */
    private void generateBigPdf(File target, int pages) throws IOException {
        try (PDDocument doc = new PDDocument()) {
            for (int i = 0; i < pages; i++) {
                PDPage page = new PDPage(PDRectangle.A4);
                doc.addPage(page);
                // 噪声图（PNG 压缩率低，模拟扫描版大文件）
                BufferedImage noise = new BufferedImage(220, 220, BufferedImage.TYPE_INT_RGB);
                int[] pixels = new int[220 * 220];
                ThreadLocalRandom rnd = ThreadLocalRandom.current();
                for (int p = 0; p < pixels.length; p++) {
                    pixels[p] = rnd.nextInt(0xFFFFFF);
                }
                noise.setRGB(0, 0, 220, 220, pixels, 0, 220);
                PDImageXObject image = LosslessFactory.createFromImage(doc, noise);
                // 每页绘制噪声图 + 一条彩色线段（模拟扫描版内容，无需字体）
                try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                    cs.drawImage(image, 60, 400, 220, 220);
                    cs.setStrokingColor(0.4f, 0.2f, 0.1f);
                    cs.setLineWidth(2);
                    cs.moveTo(60, 350);
                    cs.lineTo(500, 350);
                    cs.stroke();
                }
            }
            doc.save(target);
        }
    }

    /**
     * 当前已用堆内存（粗测，供对比参考）
     *
     * @return 已用字节数
     */
    private long usedHeap() {
        Runtime rt = Runtime.getRuntime();
        return rt.totalMemory() - rt.freeMemory();
    }
}
