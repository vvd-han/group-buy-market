package com.vvd.config;

import java.util.concurrent.TimeUnit;
import okhttp3.OkHttpClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author hanjiazhi
 * @description OkHttp 客户端配置（用于拼团成团/退单后的外部 HTTP 回调请求）
 * @create 2026/11/30 10:45
 */
@Configuration
public class OKHttpClientConfig {

    /**
     * 注册全局复用的 OkHttpClient Bean，配置合理的连接与读写超时防止回调阻塞线程
     *
     * @return OkHttpClient 实例
     */
    @Bean
    public OkHttpClient httpClient() {
        return new OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build();
    }

}
