package com.vvd.domain.trade.model.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author hanjiazhi
 * @description 回调通知任务领域实体（承载待发回调的完整信息与分布式锁键生成能力）
 * @create 2026/11/30 10:48
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class NotifyTaskEntity {

    /**
     * 拼单组队ID
     */
    private String teamId;
    /**
     * 回调类型（HTTP / MQ）
     */
    private String notifyType;
    /**
     * 回调消息路由键（MQ 方式使用）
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
     * 回调参数 JSON
     */
    private String parameterJson;
    /**
     * 任务唯一标识（同拼团不同事件如成团/退单互不冲突）
     */
    private String uuid;

    /**
     * 生成分布式锁 Key，防止多实例并发执行同一条回调任务造成重复通知
     *
     * @return Redis 分布式锁键
     */
    public String lockKey() {
        return "notify_job_lock_key_" + this.uuid;
    }

}
