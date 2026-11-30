package com.vvd.domain.trade.model.valobj;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * @author hanjiazhi
 * @description 拼团回调通知方式枚举（支持 HTTP 同步回调与 MQ 异步消息双通道）
 * @create 2026/11/30 10:48
 */
@Getter
@AllArgsConstructor
@NoArgsConstructor
public enum NotifyTypeEnumVO {

    HTTP("HTTP", "HTTP回调"),
    MQ("MQ", "MQ消息通知"),
    ;

    private String code;
    private String info;

}
