package com.vvd.domain.activity.model.entity;

import java.util.Date;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author hanjiazhi
 * @description 首页拼团进行中队伍明细实体（聚合用户订单与拼团主单的进度、有效期信息）
 * @create 2026/12/01 11:22
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UserGroupBuyOrderDetailEntity {

    /**
     * 发起/参与拼团的用户ID
     */
    private String userId;
    /**
     * 拼单组队ID
     */
    private String teamId;
    /**
     * 活动ID
     */
    private Long activityId;
    /**
     * 成团目标人数
     */
    private Integer targetCount;
    /**
     * 已完成支付人数
     */
    private Integer completeCount;
    /**
     * 已锁单占坑人数
     */
    private Integer lockCount;
    /**
     * 拼团有效开始时间
     */
    private Date validStartTime;
    /**
     * 拼团有效结束时间
     */
    private Date validEndTime;
    /**
     * 外部交易单号（方便用户继续支付未完成订单）
     */
    private String outTradeNo;
    /**
     * 渠道
     */
    private String source;
    /**
     * 来源
     */
    private String channel;

}
