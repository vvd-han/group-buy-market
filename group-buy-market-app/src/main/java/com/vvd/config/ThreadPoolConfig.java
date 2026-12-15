package com.vvd.config;

import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * @author hanjiazhi
 * @description 业务线程池配置（支持将父线程 SLF4J MDC 链路上下文透传到异步工作线程）
 * @create 2026/12/04 12:03
 */
@EnableAsync
@Configuration
@EnableConfigurationProperties(ThreadPoolConfigProperties.class)
public class ThreadPoolConfig {

    @Bean
    @ConditionalOnMissingBean(ThreadPoolExecutor.class)
    public ThreadPoolExecutor threadPoolExecutor(ThreadPoolConfigProperties properties) {
        return new ThreadPoolExecutor(
            properties.getCorePoolSize(),
            properties.getMaxPoolSize(),
            properties.getKeepAliveTime(),
            TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(properties.getBlockQueueSize()),
            Executors.defaultThreadFactory(),
            new ThreadPoolExecutor.AbortPolicy()) {

            @Override
            public void execute(Runnable command) {
                // 在提交任务的父线程中捕获当前 MDC 快照（包含 trace-id）
                Map<String, String> parentContext = MDC.getCopyOfContextMap();
                super.execute(() -> {
                    Map<String, String> previous = MDC.getCopyOfContextMap();
                    try {
                        if (null != parentContext) {
                            MDC.setContextMap(parentContext);
                        } else {
                            MDC.clear();
                        }
                        command.run();
                    } finally {
                        // 执行完毕后恢复或清空子线程 MDC，防止线程池复用造成上下文泄漏
                        if (null != previous) {
                            MDC.setContextMap(previous);
                        } else {
                            MDC.clear();
                        }
                    }
                });
            }
        };
    }

}
