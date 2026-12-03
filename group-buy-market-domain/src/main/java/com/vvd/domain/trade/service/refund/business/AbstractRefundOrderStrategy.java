package com.vvd.domain.trade.service.refund.business;

import com.alibaba.fastjson.JSON;
import com.vvd.domain.trade.adapter.repository.ITradeRepository;
import com.vvd.domain.trade.model.entity.NotifyTaskEntity;
import com.vvd.domain.trade.model.valobj.TeamRefundSuccess;
import com.vvd.domain.trade.service.ITradeTaskService;
import com.vvd.domain.trade.service.lock.factory.TradeLockRuleFilterFactory;
import java.util.Map;
import java.util.concurrent.ThreadPoolExecutor;
import javax.annotation.Resource;
import lombok.extern.slf4j.Slf4j;

/**
 * @author hanjiazhi
 * @description 退单策略抽象基类（封装共用依赖、异步回调触发与锁单库存恢复模板逻辑）
 * @create 2026/12/02 22:08
 */
@Slf4j
public abstract class AbstractRefundOrderStrategy implements IRefundOrderStrategy {

    @Resource
    protected ITradeRepository repository;

    @Resource
    protected ITradeTaskService tradeTaskService;

    @Resource
    protected ThreadPoolExecutor threadPoolExecutor;

    /**
     * 退单落库成功后，通过线程池异步立即推送一次本地回调任务（失败时由定时 Job 补偿）
     *
     * @param notifyTaskEntity 落库后的回调任务实体
     * @param refundType       退单场景中文描述（用于日志定位）
     */
    protected void sendRefundNotifyMessage(NotifyTaskEntity notifyTaskEntity, String refundType) {
        if (null != notifyTaskEntity) {
            threadPoolExecutor.execute(() -> {
                Map<String, Integer> notifyResultMap = null;
                try {
                    notifyResultMap = tradeTaskService.execNotifyJob(notifyTaskEntity);
                    log.info("回调通知交易退单({}) result:{}", refundType, JSON.toJSONString(notifyResultMap));
                } catch (Exception e) {
                    // 异步推送失败不回滚已提交的退单事务，交给 notify_task 定时补偿任务重试
                    log.error("回调通知交易退单失败({}) result:{}", refundType, JSON.toJSONString(notifyResultMap), e);
                }
            });
        }
    }

    /**
     * 通用锁单库存恢复模板：拼接队伍恢复 Key 并调用仓储层幂等累加 Redis 恢复计数
     *
     * @param teamRefundSuccess 退单成功消息载荷
     * @param refundType        退单场景中文描述
     * @throws Exception 执行异常
     */
    protected void doReverseStock(TeamRefundSuccess teamRefundSuccess, String refundType) throws Exception {
        log.info("退单；恢复锁单量 - {} userId:{} activityId:{} teamId:{} orderId:{}",
            refundType, teamRefundSuccess.getUserId(), teamRefundSuccess.getActivityId(),
            teamRefundSuccess.getTeamId(), teamRefundSuccess.getOrderId());
        // 1. 生成该拼团队伍对应的锁单恢复 Redis Key
        String recoveryTeamStockKey = TradeLockRuleFilterFactory.generateRecoveryTeamStockKey(
            teamRefundSuccess.getActivityId(), teamRefundSuccess.getTeamId());
        // 2. 以 orderId 为防重维度，幂等累加恢复计数
        repository.refund2AddRecovery(recoveryTeamStockKey, teamRefundSuccess.getOrderId());
    }

}
