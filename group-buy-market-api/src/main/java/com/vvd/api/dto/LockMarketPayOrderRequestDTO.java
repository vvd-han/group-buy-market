package com.vvd.api.dto;

import lombok.Data;

/**
 * @author Fuzhengwei bugstack.cn @小傅哥
 * @description 营销支付锁单请求对象
 * @create 2025-01-11 13:55
 */
@Data
public class LockMarketPayOrderRequestDTO {

    // 用户ID
    private String userId;
    // 拼单组队ID - 可为空，为空则创建新组队ID
    private String teamId;
    // 活动ID
    private Long activityId;
    // 商品ID
    private String goodsId;
    // 渠道
    private String source;
    // 来源
    private String channel;
    // 外部交易单号
    private String outTradeNo;
    // 回调配置（支持 HTTP 回调地址或 MQ 异步通知）
    private NotifyConfigVO notifyConfigVO;

    /**
     * 快捷配置 HTTP 回调方式
     *
     * @param url 回调接口地址
     */
    public void setNotifyUrl(String url) {
        NotifyConfigVO config = new NotifyConfigVO();
        config.setNotifyType("HTTP");
        config.setNotifyUrl(url);
        this.notifyConfigVO = config;
    }

    /**
     * 快捷配置 MQ 异步回调方式（使用平台默认成团主题）
     */
    public void setNotifyMQ() {
        NotifyConfigVO config = new NotifyConfigVO();
        config.setNotifyType("MQ");
        this.notifyConfigVO = config;
    }

    /**
     * @author hanjiazhi
     * @description 锁单回调通知配置参数
     * @create 2026/12/15 22:05
     */
    @Data
    public static class NotifyConfigVO {

        /**
         * 回调方式：HTTP 或 MQ
         */
        private String notifyType;
        /**
         * 回调 MQ 主题（MQ 方式可选）
         */
        private String notifyMQ;
        /**
         * 回调 HTTP 地址（HTTP 方式必填）
         */
        private String notifyUrl;

    }

}
