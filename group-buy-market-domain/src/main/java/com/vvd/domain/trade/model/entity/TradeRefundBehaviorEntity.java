package com.vvd.domain.trade.model.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * @author hanjiazhi
 * @description 交易退单行为结果实体
 * @create 2026/12/02 12:56
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class TradeRefundBehaviorEntity {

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
     * 退单结果行为枚举（成功 / 幂等重复 / 失败）
     */
    private TradeRefundBehaviorEnum tradeRefundBehaviorEnum;

    /**
     * 退单行为状态枚举
     */
    @Getter
    @AllArgsConstructor
    @NoArgsConstructor
    public enum TradeRefundBehaviorEnum {

        SUCCESS("success", "成功"),
        REPEAT("repeat", "重复"),
        FAIL("fail", "失败"),
        ;

        /**
         * 行为编码
         */
        private String code;

        /**
         * 行为说明
         */
        private String info;
    }

}
