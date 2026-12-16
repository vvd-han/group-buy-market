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
 * @description 拼团组队主单实体对象（领域层用于承载拼团进度、状态与有效时间窗）
 * @create 2026/11/29 16:48
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class GroupBuyTeamEntity {

    /**
     * 拼单组队ID
     */
    private String teamId;
    /**
     * 活动ID
     */
    private Long activityId;
    /**
     * 目标数量（成团所需总人数）
     */
    private Integer targetCount;
    /**
     * 完成数量（已支付完成人数）
     */
    private Integer completeCount;
    /**
     * 锁单数量（已占坑人数）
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
     * 成团回调通知配置（包含 HTTP/MQ 类型、地址与主题）
     */
    private NotifyConfigVO notifyConfigVO;

}
