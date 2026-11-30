package com.vvd.infrastructure.gateway;

import com.vvd.types.enums.ResponseCode;
import com.vvd.types.exception.AppException;
import javax.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import org.springframework.stereotype.Service;

/**
 * @author hanjiazhi
 * @description 拼团 HTTP 回调网关服务（封装 OkHttp POST JSON 外部调用）
 * @create 2026/11/30 14:12
 */
@Slf4j
@Service
public class GroupBuyNotifyService {

    @Resource
    private OkHttpClient okHttpClient;

    /**
     * 向外部回调地址发送 POST JSON 请求并返回响应体文本
     *
     * @param apiUrl               外部回调接口 URL
     * @param notifyRequestDTOJSON 回调载荷 JSON 字符串
     * @return 外部接口响应内容（约定返回 "success" 表示接收成功）
     */
    public String groupBuyNotify(String apiUrl, String notifyRequestDTOJSON) throws Exception {
        try {
            // 1. 构建 JSON POST 请求
            MediaType mediaType = MediaType.parse("application/json; charset=utf-8");
            RequestBody body = RequestBody.create(mediaType, notifyRequestDTOJSON);
            Request request = new Request.Builder()
                .url(apiUrl)
                .post(body)
                .addHeader("content-type", "application/json")
                .build();

            // 2. 执行 HTTP 调用并使用 try-with-resources 确保响应流关闭，避免连接池泄漏
            try (Response response = okHttpClient.newCall(request).execute()) {
                return null != response.body() ? response.body().string() : null;
            }
        } catch (Exception e) {
            log.error("拼团回调 HTTP 接口服务异常 {}", apiUrl, e);
            throw new AppException(ResponseCode.HTTP_EXCEPTION);
        }
    }

}
