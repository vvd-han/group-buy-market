package com.vvd.api.dto;

import java.util.Date;
import lombok.Data;

/**
 * @author hanjiazhi
 * @description 营销支付订单结算请求对象
 * @create 2026/11/29 21:36
 */
@Data
public class SettlementMarketPayOrderRequestDTO {

    /**
     * 渠道
     */
    private String source;
    /**
     * 来源
     */
    private String channel;
    /**
     * 用户ID
     */
    private String userId;
    /**
     * 外部交易单号
     */
    private String outTradeNo;
    /**
     * 外部交易支付完成时间
     */
    private Date outTradeTime;

}
