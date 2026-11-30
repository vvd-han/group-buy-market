package com.vvd.api.dto;

import java.util.List;
import lombok.Data;

/**
 * @author hanjiazhi
 * @description 拼团成团回调请求参数对象（通知外部商城哪些订单已完成拼团）
 * @create 2026/11/30 14:37
 */
@Data
public class NotifyRequestDTO {

    /**
     * 拼单组队ID
     */
    private String teamId;

    /**
     * 该团下所有已支付完成的外部交易单号列表
     */
    private List<String> outTradeNoList;

}
