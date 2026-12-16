package com.vvd.domain.trade.service.settlement;

import com.alibaba.fastjson.JSON;
import com.vvd.domain.trade.adapter.repository.ITradeRepository;
import com.vvd.domain.trade.model.aggregate.GroupBuyTeamSettlementAggregate;
import com.vvd.domain.trade.model.entity.GroupBuyTeamEntity;
import com.vvd.domain.trade.model.entity.TradePaySettlementEntity;
import com.vvd.domain.trade.model.entity.TradePaySuccessEntity;
import com.vvd.domain.trade.model.entity.TradeSettlementRuleCommandEntity;
import com.vvd.domain.trade.model.entity.TradeSettlementRuleFilterBackEntity;
import com.vvd.domain.trade.model.entity.UserEntity;
import com.vvd.domain.trade.service.ITradeSettlementOrderService;
import com.vvd.domain.trade.service.ITradeTaskService;
import com.vvd.domain.trade.service.settlement.factory.TradeSettlementRuleFilterFactory;
import com.vvd.types.design.framework.link.model2.chain.BusinessLinkedList;
import java.util.Map;
import java.util.concurrent.ThreadPoolExecutor;
import javax.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * @author hanjiazhi
 * @description 拼团交易结算服务实现（编排结算规则责任链与事务结算落库）
 * @create 2026/11/29 17:15
 */
@Slf4j
@Service
public class TradeSettlementOrderService implements ITradeSettlementOrderService {

    @Resource
    private ITradeRepository repository;

    /**
     * 交易结算规则过滤责任链（由 TradeSettlementRuleFilterFactory 装配并注入）
     */
    @Resource
    private BusinessLinkedList<TradeSettlementRuleCommandEntity, TradeSettlementRuleFilterFactory.DynamicContext, TradeSettlementRuleFilterBackEntity> tradeSettlementRuleFilter;

    @Resource
    private ITradeTaskService tradeTaskService;

    @Resource
    private ThreadPoolExecutor threadPoolExecutor;

    /**
     * 执行拼团支付订单结算：过4节点规则链 -> 组装结算聚合对象 -> 仓储层原子结算落库
     *
     * @param tradePaySuccessEntity 支付成功通知实体
     * @return 结算完成结果实体
     */
    @Override
    public TradePaySettlementEntity settlementMarketPayOrder(TradePaySuccessEntity tradePaySuccessEntity)
        throws Exception {
        log.info("拼团交易-支付订单结算:{} outTradeNo:{}",
            tradePaySuccessEntity.getUserId(), tradePaySuccessEntity.getOutTradeNo());

        // 1. 执行结算规则过滤链（依次校验：渠道黑名单 -> 有效锁单 -> 拼团时间窗 -> 封装队伍快照）
        TradeSettlementRuleFilterBackEntity tradeSettlementRuleFilterBackEntity = tradeSettlementRuleFilter.apply(
            TradeSettlementRuleCommandEntity.builder()
                .source(tradePaySuccessEntity.getSource())
                .channel(tradePaySuccessEntity.getChannel())
                .userId(tradePaySuccessEntity.getUserId())
                .outTradeNo(tradePaySuccessEntity.getOutTradeNo())
                .outTradeTime(tradePaySuccessEntity.getOutTradeTime())
                .build(),
            new TradeSettlementRuleFilterFactory.DynamicContext());

        String teamId = tradeSettlementRuleFilterBackEntity.getTeamId();

        // 2. 还原拼团组队实体（复用责任链查出的最新快照，避免再次查库）
        GroupBuyTeamEntity groupBuyTeamEntity = GroupBuyTeamEntity.builder()
            .teamId(tradeSettlementRuleFilterBackEntity.getTeamId())
            .activityId(tradeSettlementRuleFilterBackEntity.getActivityId())
            .targetCount(tradeSettlementRuleFilterBackEntity.getTargetCount())
            .completeCount(tradeSettlementRuleFilterBackEntity.getCompleteCount())
            .lockCount(tradeSettlementRuleFilterBackEntity.getLockCount())
            .status(tradeSettlementRuleFilterBackEntity.getStatus())
            .validStartTime(tradeSettlementRuleFilterBackEntity.getValidStartTime())
            .validEndTime(tradeSettlementRuleFilterBackEntity.getValidEndTime())
            .notifyUrl(tradeSettlementRuleFilterBackEntity.getNotifyUrl())
            .notifyConfigVO(tradeSettlementRuleFilterBackEntity.getNotifyConfigVO())
            .build();

        // 3. 构建拼团结算聚合对象
        GroupBuyTeamSettlementAggregate groupBuyTeamSettlementAggregate = GroupBuyTeamSettlementAggregate.builder()
            .userEntity(UserEntity.builder().userId(tradePaySuccessEntity.getUserId()).build())
            .groupBuyTeamEntity(groupBuyTeamEntity)
            .tradePaySuccessEntity(tradePaySuccessEntity)
            .build();

        // 4. 调用仓储层在本地事务内完成结算（满员时同步写入 notify_task 本地消息表）
        boolean isNotify = repository.settlementMarketPayOrder(groupBuyTeamSettlementAggregate);
        // 5. 若本单触发满员成团，提交线程池异步立即执行一次回调；即使失败也有定时 Job 扫 notify_task 兜底补偿
        if (isNotify) {
            threadPoolExecutor.execute(() -> {
                try {
                    Map<String, Integer> notifyResultMap = tradeTaskService.execNotifyJob(teamId);
                    log.info("成团异步回调通知完成 teamId:{} result:{}", teamId, JSON.toJSONString(notifyResultMap));
                } catch (Exception e) {
                    log.error("成团异步回调通知异常 teamId:{}", teamId, e);
                }
            });
        }

        log.info("拼团交易-支付订单结算完成:{} teamId:{} isNotify:{}",
            tradePaySuccessEntity.getUserId(), teamId, isNotify);

        // 5. 返回结算结果信息
        return TradePaySettlementEntity.builder()
            .source(tradePaySuccessEntity.getSource())
            .channel(tradePaySuccessEntity.getChannel())
            .userId(tradePaySuccessEntity.getUserId())
            .teamId(teamId)
            .activityId(groupBuyTeamEntity.getActivityId())
            .outTradeNo(tradePaySuccessEntity.getOutTradeNo())
            .build();
    }

}
