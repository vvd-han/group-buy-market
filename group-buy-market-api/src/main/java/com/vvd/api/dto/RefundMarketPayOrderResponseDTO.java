package com.vvd.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author hanjiazhi
 * @description 营销拼团退单响应结果对象
 * @create 2026/12/03 11:59
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class RefundMarketPayOrderResponseDTO {

    /**
     * 用户ID
     */
    private String userId;

    /**
     * 预购订单ID
     */
    private String orderId;

    /**
     * 拼单组队ID
     */
    private String teamId;

    /**
     * 退单行为状态码（success / repeat / fail）
     */
    private String code;

    /**
     * 退单行为状态说明
     */
    private String info;

}
