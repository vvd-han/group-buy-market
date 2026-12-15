package com.vvd.test.config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.vvd.config.TraceIdFilter;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import javax.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.slf4j.MDC;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * @author hanjiazhi
 * @description Day 9 可观测性验收测试（TraceIdFilter 透传与清理、线程池异步 MDC 透传、Actuator/Prometheus 监控端点）
 * @create 2026/12/04 12:05
 */
@Slf4j
@RunWith(SpringRunner.class)
@SpringBootTest
@AutoConfigureMockMvc
public class ObservabilityTest {

    @Resource
    private MockMvc mockMvc;

    @Resource
    private ThreadPoolExecutor threadPoolExecutor;

    /**
     * 验证 TraceIdFilter 自动生成 32 位 TraceId、透传上游 X-Trace-Id，并在请求结束后清空 MDC
     */
    @Test
    public void test_trace_id_filter_and_actuator_health() throws Exception {
        // 1. 不传 X-Trace-Id -> 自动生成 32 位无横线 UUID 并写入响应头
        MvcResult autoResult = mockMvc.perform(get("/actuator/health"))
            .andExpect(status().isOk())
            .andExpect(header().exists(TraceIdFilter.TRACE_ID_HEADER))
            .andReturn();
        String generatedTraceId = autoResult.getResponse().getHeader(TraceIdFilter.TRACE_ID_HEADER);
        assertNotNull(generatedTraceId);
        assertEquals(32, generatedTraceId.length());
        assertNull("请求结束后必须清空 MDC 防止线程复用串号", MDC.get(TraceIdFilter.TRACE_ID));

        // 2. 携带上游 X-Trace-Id -> 原样透传回响应头
        String upstreamTraceId = "trace-upstream-20261204";
        mockMvc.perform(get("/actuator/health").header(TraceIdFilter.TRACE_ID_HEADER, upstreamTraceId))
            .andExpect(status().isOk())
            .andExpect(header().string(TraceIdFilter.TRACE_ID_HEADER, upstreamTraceId));
        assertNull(MDC.get(TraceIdFilter.TRACE_ID));
    }

    /**
     * 验证 Prometheus 监控指标端点就绪且携带 application=group-buy-market 标签
     */
    @Test
    public void test_prometheus_metrics_endpoint() throws Exception {
        MvcResult result = mockMvc.perform(get("/actuator/prometheus"))
            .andExpect(status().isOk())
            .andReturn();
        String body = result.getResponse().getContentAsString();
        assertTrue("Prometheus 指标应包含 JVM 内存指标", body.contains("jvm_memory_used_bytes"));
        assertTrue("Prometheus 指标应携带 application 标签", body.contains("application=\"group-buy-market\""));
        log.info("Prometheus 指标端点就绪，返回字节数:{}", body.length());
    }

    /**
     * 验证业务线程池可将父线程 MDC trace-id 精准透传至异步子线程，且任务结束后自动清理无残留
     */
    @Test
    public void test_thread_pool_mdc_propagation_and_cleanup() throws Exception {
        String expectedTraceId = "async-trace-99887766";
        try {
            MDC.put(TraceIdFilter.TRACE_ID, expectedTraceId);
            String childTraceId = CompletableFuture.supplyAsync(
                () -> {
                    log.info("异步工作线程执行任务，自动携带父线程 trace-id");
                    return MDC.get(TraceIdFilter.TRACE_ID);
                }, threadPoolExecutor).get(5, TimeUnit.SECONDS);
            assertEquals("异步子线程应继承父线程 trace-id", expectedTraceId, childTraceId);
        } finally {
            MDC.clear();
        }

        // 父线程清空 MDC 后再次提交任务，验证工作线程无脏 trace-id 残留
        String cleanChildTraceId = CompletableFuture.supplyAsync(
            () -> MDC.get(TraceIdFilter.TRACE_ID), threadPoolExecutor).get(5, TimeUnit.SECONDS);
        assertNull("无上游 MDC 时异步线程不应残留旧 trace-id", cleanChildTraceId);
    }

}
