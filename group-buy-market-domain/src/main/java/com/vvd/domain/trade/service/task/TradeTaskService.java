package com.vvd.domain.trade.service.task;

import com.alibaba.fastjson.JSON;
import com.vvd.domain.trade.adapter.port.ITradePort;
import com.vvd.domain.trade.adapter.repository.ITradeRepository;
import com.vvd.domain.trade.model.entity.NotifyTaskEntity;
import com.vvd.domain.trade.service.ITradeTaskService;
import com.vvd.types.enums.NotifyTaskHTTPEnumVO;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * @author hanjiazhi
 * @description 拼团交易回调任务服务实现（驱动回调执行与 0初始 -> 1完成 / 2重试 / 3失败 状态流转）
 * @create 2026/11/30 10:48
 */
@Slf4j
@Service
public class TradeTaskService implements ITradeTaskService {

    @Resource
    private ITradeRepository repository;

    @Resource
    private ITradePort port;

    /**
     * 扫描并执行所有待处理/待重试的回调任务
     *
     * @return 本次批次执行统计
     */
    @Override
    public Map<String, Integer> execNotifyJob() throws Exception {
        log.info("拼团交易-执行全部未完成回调通知任务");
        List<NotifyTaskEntity> notifyTaskEntityList = repository.queryUnExecutedNotifyTaskList();
        return execNotifyJob(notifyTaskEntityList);
    }

    /**
     * 扫描并执行指定拼团队伍的回调任务
     *
     * @param teamId 拼单组队ID
     * @return 本次批次执行统计
     */
    @Override
    public Map<String, Integer> execNotifyJob(String teamId) throws Exception {
        log.info("拼团交易-执行指定拼团回调通知任务 teamId:{}", teamId);
        List<NotifyTaskEntity> notifyTaskEntityList = repository.queryUnExecutedNotifyTaskList(teamId);
        return execNotifyJob(notifyTaskEntityList);
    }

    /**
     * 直接执行单条回调任务
     *
     * @param notifyTaskEntity 回调任务实体
     * @return 执行统计
     */
    @Override
    public Map<String, Integer> execNotifyJob(NotifyTaskEntity notifyTaskEntity) throws Exception {
        log.info("拼团交易-执行单条回调通知任务 teamId:{} task:{}",
            notifyTaskEntity.getTeamId(), JSON.toJSONString(notifyTaskEntity));
        return execNotifyJob(Collections.singletonList(notifyTaskEntity));
    }

    /**
     * 批量遍历执行回调任务并按返回结果推进本地消息表状态机
     *
     * @param notifyTaskEntityList 待执行任务列表
     * @return 统计结果 Map
     */
    private Map<String, Integer> execNotifyJob(List<NotifyTaskEntity> notifyTaskEntityList) throws Exception {
        int successCount = 0;
        int errorCount = 0;
        int retryCount = 0;

        for (NotifyTaskEntity notifyTask : notifyTaskEntityList) {
            // 通过端口发送通知：返回 success(成功)、error(失败)、null(未抢到分布式锁，跳过)
            String response = port.groupBuyNotify(notifyTask);

            if (NotifyTaskHTTPEnumVO.SUCCESS.getCode().equals(response)) {
                int updateCount = repository.updateNotifyTaskStatusSuccess(notifyTask);
                if (1 == updateCount) {
                    successCount += 1;
                }
            } else if (NotifyTaskHTTPEnumVO.ERROR.getCode().equals(response)) {
                // 超过最大重试阈值（历史已尝试 > 4 次）则标记为终态失败，防止坏任务无限重试打满队列
                if (null != notifyTask.getNotifyCount() && notifyTask.getNotifyCount() > 4) {
                    int updateCount = repository.updateNotifyTaskStatusError(notifyTask);
                    if (1 == updateCount) {
                        errorCount += 1;
                    }
                } else {
                    int updateCount = repository.updateNotifyTaskStatusRetry(notifyTask);
                    if (1 == updateCount) {
                        retryCount += 1;
                    }
                }
            }
        }

        Map<String, Integer> resultMap = new HashMap<>();
        resultMap.put("waitCount", notifyTaskEntityList.size());
        resultMap.put("successCount", successCount);
        resultMap.put("errorCount", errorCount);
        resultMap.put("retryCount", retryCount);
        return resultMap;
    }

}
