package com.vvd.domain.trade.model.entity;

import com.vvd.domain.trade.model.valobj.NotifyConfigVO;
import com.vvd.types.enums.GroupBuyOrderEnumVO;
import java.util.Date;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author hanjiazhi
 * @description 拼团交易结算规则过滤返回实体（结算责任链返回值 R，携带校验通过后的拼团队伍快照）
 * @create 2026/11/29 16:48
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class TradeSettlementRuleFilterBackEntity {

    /**
     * 拼单组队ID
     */
    private String teamId;
    /**
     * 活动ID
     */
    private Long activityId;
    /**
     * 目标数量
     */
    private Integer targetCount;
    /**
     * 完成数量
     */
    private Integer completeCount;
    /**
     * 锁单数量
     */
    private Integer lockCount;
    /**
     * 拼团状态（0-拼单中、1-完成、2-失败、3-完成-含退单）
     */
    private GroupBuyOrderEnumVO status;
    /**
     * 拼团有效开始时间
     */
    private Date validStartTime;
    /**
     * 拼团有效结束时间
     */
    private Date validEndTime;
    /**
     * 成团回调地址
     */
    private String notifyUrl;
    /**
     * 成团回调通知配置（透传至结算落库生成对应 HTTP/MQ 任务）
     */
    private NotifyConfigVO notifyConfigVO;

}
