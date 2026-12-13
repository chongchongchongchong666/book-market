package com.bookmarket;

import org.mybatis.spring.annotation.MapperScan;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/**
 * 二手书交易市场商城系统 · 启动类
 *
 * <p>本类是整个 Spring Boot 应用的入口，职责包括：</p>
 * <ul>
 *   <li>通过 {@code @SpringBootApplication} 开启自动配置 + 组件扫描（IoC 容器初始化）；</li>
 *   <li>通过 {@code @MapperScan} 扫描 com.bookmarket.mapper 包下的 Mapper/DAO 接口，
 *       由 MyBatis 生成代理实现并注册为 Spring Bean（依赖注入基础）；</li>
 *   <li>通过 {@code @EnableCaching} 开启声明式缓存（热点只读数据如书籍分类走内存缓存，
 *       降低数据库压力，生产可无缝切换 Redis 等分布式缓存）；</li>
 *   <li>通过 {@code @EnableScheduling} 开启定时任务（超时未支付订单自动关单，
 *       释放被僵尸订单长期占用的库存）；</li>
 *   <li>调用 SpringApplication.run 启动内嵌 Tomcat，默认端口 8080。</li>
 * </ul>
 *
 * @author book-market
 */
@SpringBootApplication
@MapperScan("com.bookmarket.mapper")
@EnableCaching
@EnableScheduling
public class BookMarketApplication {

    /**
     * 应用主入口方法
     *
     * @param args 命令行参数
     */
    public static void main(String[] args) {
        // 先把数据类相对路径锚定为绝对路径（防止 IDE/命令行工作目录不同导致文件解析错位）
        anchorDataPaths();
        SpringApplication.run(BookMarketApplication.class, args);
    }

    /**
     * 数据路径锚定：把 book.upload-dir / book.vault-dir 由相对路径改写为「项目根」下的绝对路径。
     *
     * <p>背景：两个配置默认为 ./uploads、./data/vault（相对路径），其解析依赖 JVM 工作目录。
     * 若从 IDE 以工作区根为 cwd 启动（Maven 项目位于子目录 book-market/），相对路径会错位到
     * 工作区根，导致已导入 PDF 预览文件（受控资源库 vault）与封面图片全部找不到（404/500）。</p>
     *
     * <p>方案：启动时探测项目根（含 pom.xml 与 src/main/resources 的候选目录），
     * 通过系统属性（优先级高于 application.properties）写入绝对路径；
     * 配置中已是绝对路径时保持原值不变。任何工作目录启动均稳定可用。</p>
     */
    private static void anchorDataPaths() {
        // 候选项目根：当前工作目录 / 其下的 book-market 子目录（覆盖 IDE 以工作区根启动的场景）
        Path cwd = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
        Path root = Stream.of(cwd.resolve("book-market"), cwd)
                .filter(p -> Files.exists(p.resolve("pom.xml"))
                        && Files.exists(p.resolve("src/main/resources/application.properties")))
                .findFirst()
                .orElse(cwd);
        String uploadDir = toAbsolute(root, "book.upload-dir", "./uploads");
        String vaultDir = toAbsolute(root, "book.vault-dir", "./data/vault");
        LoggerFactory.getLogger(BookMarketApplication.class)
                .info("数据路径锚定完成：uploadDir={}, vaultDir={}（项目根：{}）", uploadDir, vaultDir, root);
    }

    /**
     * 将配置键对应的相对路径锚定到项目根并回写系统属性
     *
     * @param root        项目根目录
     * @param key         配置键（如 book.upload-dir）
     * @param defaultPath 默认相对路径
     * @return 锚定后的绝对路径字符串
     */
    private static String toAbsolute(Path root, String key, String defaultPath) {
        String current = System.getProperty(key);
        Path path = Path.of(current == null || current.isBlank() ? defaultPath : current);
        if (!path.isAbsolute()) {
            path = root.resolve(path).normalize();
        }
        System.setProperty(key, path.toString());
        return path.toString();
    }
}
