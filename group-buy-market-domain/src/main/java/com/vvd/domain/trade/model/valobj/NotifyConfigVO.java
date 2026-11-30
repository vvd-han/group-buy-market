package com.vvd.domain.trade.model.valobj;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author hanjiazhi
 * @description 拼团回调通知配置值对象（封装回调方式、HTTP地址或MQ路由键）
 * @create 2026/11/30 10:48
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class NotifyConfigVO {

    /**
     * 回调方式（HTTP / MQ）
     */
    private NotifyTypeEnumVO notifyType;
    /**
     * 回调消息主题路由键（MQ 方式使用）
     */
    private String notifyMQ;
    /**
     * 回调接口地址（HTTP 方式使用）
     */
    private String notifyUrl;

}
