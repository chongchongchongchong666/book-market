package com.bookmarket.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * 异步任务配置类
 *
 * <p>开启 Spring 异步方法支持，并提供 PDF 解析专用线程池：
 * 大文件 PDF 的合并/校验/解析/封面渲染链路在后台线程执行，
 * 上传完成接口秒级返回，前端轮询任务状态获取解析结果，
 * 彻底消除「同步解析阻塞请求导致长时间等待」的问题。</p>
 *
 * @author book-market
 */
@Configuration
@EnableAsync
public class AsyncConfig {

    /**
     * PDF 解析专用线程池
     *
     * <p>核心 2 线程 / 最大 4 线程 / 队列 50：
     * 限制并发解析数量保护 CPU 与磁盘 IO（解析是 CPU+IO 密集型），
     * 队列满时由调用线程兜底执行（退化为同步，保证任务不丢）。</p>
     *
     * @return 线程池执行器
     */
    @Bean("pdfParseExecutor")
    public ThreadPoolTaskExecutor pdfParseExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);                       // 核心线程数
        executor.setMaxPoolSize(4);                        // 最大线程数
        executor.setQueueCapacity(50);                     // 等待队列
        executor.setThreadNamePrefix("pdf-parse-");        // 线程名前缀（便于 jstack 排查）
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.initialize();
        return executor;
    }
}
