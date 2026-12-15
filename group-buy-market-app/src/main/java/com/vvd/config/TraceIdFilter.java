package com.vvd.config;

import java.io.IOException;
import java.util.UUID;
import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * @author hanjiazhi
 * @description 全链路日志 TraceId 过滤器（负责生成/透传 X-Trace-Id 并绑定 SLF4J MDC 上下文）
 * @create 2026/12/04 12:03
 */
@Component
public class TraceIdFilter extends OncePerRequestFilter {

    /**
     * 与 logback-spring.xml 中 %X{trace-id} 保持一致的 MDC 键名
     */
    public static final String TRACE_ID = "trace-id";

    /**
     * HTTP 请求/响应透传链路 ID 的标准 Header 名
     */
    public static final String TRACE_ID_HEADER = "X-Trace-Id";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
        throws ServletException, IOException {
        try {
            // 优先复用上游网关传入的 X-Trace-Id，缺失时自动生成无横线 32 位 UUID
            String traceId = request.getHeader(TRACE_ID_HEADER);
            if (StringUtils.isBlank(traceId)) {
                traceId = UUID.randomUUID().toString().replace("-", "");
            }
            MDC.put(TRACE_ID, traceId);
            // 回写到响应头，方便前端或联调工具直接按 TraceId 检索整条调用链日志
            response.setHeader(TRACE_ID_HEADER, traceId);
            filterChain.doFilter(request, response);
        } finally {
            // 必须在请求结束时清理 MDC，避免 Tomcat 工作线程复用导致不同请求日志串号
            MDC.clear();
        }
    }

}
