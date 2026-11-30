package com.vvd.domain.trade.service;

import com.vvd.domain.trade.model.entity.NotifyTaskEntity;
import java.util.Map;

/**
 * @author hanjiazhi
 * @description 拼团交易回调任务服务接口（统一承接成团与退单后的异步/定时通知调度）
 * @create 2026/11/30 10:48
 */
public interface ITradeTaskService {

    /**
     * 执行所有未完成的回调通知任务（由定时补偿 Job 调用）
     *
     * @return 执行统计结果（waitCount / successCount / errorCount / retryCount）
     * @throws Exception 执行异常
     */
    Map<String, Integer> execNotifyJob() throws Exception;

    /**
     * 执行指定拼团队伍的未完成回调通知任务（由结算成团后实时异步调用）
     *
     * @param teamId 拼单组队ID
     * @return 执行统计结果
     * @throws Exception 执行异常
     */
    Map<String, Integer> execNotifyJob(String teamId) throws Exception;

    /**
     * 直接执行单条回调通知任务
     *
     * @param notifyTaskEntity 回调任务实体
     * @return 执行统计结果
     * @throws Exception 执行异常
     */
    Map<String, Integer> execNotifyJob(NotifyTaskEntity notifyTaskEntity) throws Exception;

}
