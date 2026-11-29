package com.vvd.infrastructure.dao.po;

import java.util.Date;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author hanjiazhi
 * @description 回调通知任务持久化对象（本地消息表，保障成团/退单通知最终一致性）
 * @create 2026/11/29 21:15
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class NotifyTask {

    /**
     * 自增ID
     */
    private Long id;
    /**
     * 活动ID
     */
    private Long activityId;
    /**
     * 拼单组队ID
     */
    private String teamId;
    /**
     * 回调业务种类（如 trade_settlement、trade_unpaid2refund）
     */
    private String notifyCategory;
    /**
     * 回调类型（HTTP、MQ）
     */
    private String notifyType;
    /**
     * 回调消息主题（MQ 方式使用）
     */
    private String notifyMQ;
    /**
     * 回调接口地址（HTTP 方式使用）
     */
    private String notifyUrl;
    /**
     * 已回调重试次数
     */
    private Integer notifyCount;
    /**
     * 回调状态（0初始、1完成、2重试、3失败）
     */
    private Integer notifyStatus;
    /**
     * 回调参数 JSON
     */
    private String parameterJson;
    /**
     * 任务唯一标识（防重复插入同一通知任务）
     */
    private String uuid;
    /**
     * 创建时间
     */
    private Date createTime;
    /**
     * 更新时间
     */
    private Date updateTime;

}
