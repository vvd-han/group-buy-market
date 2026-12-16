package com.vvd.domain.trade.service.settlement.filter;

import com.vvd.domain.trade.model.entity.GroupBuyTeamEntity;
import com.vvd.domain.trade.model.entity.TradeSettlementRuleCommandEntity;
import com.vvd.domain.trade.model.entity.TradeSettlementRuleFilterBackEntity;
import com.vvd.domain.trade.service.settlement.factory.TradeSettlementRuleFilterFactory;
import com.vvd.types.design.framework.link.model2.handler.ILogicHandler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * @author hanjiazhi
 * @description 结算规则责任链结束节点（统一封装并返回校验通过后的拼团队伍快照）
 * @create 2026/11/29 17:15
 */
@Slf4j
@Service
public class EndRuleFilter implements
    ILogicHandler<TradeSettlementRuleCommandEntity, TradeSettlementRuleFilterFactory.DynamicContext, TradeSettlementRuleFilterBackEntity> {

    /**
     * 从动态上下文取出拼团主单并构造非 null 返回值，终止责任链流转
     *
     * @param requestParameter 结算规则命令入参
     * @param dynamicContext   结算责任链动态上下文
     * @return 结算规则过滤返回实体
     */
    @Override
    public TradeSettlementRuleFilterBackEntity apply(TradeSettlementRuleCommandEntity requestParameter,
        TradeSettlementRuleFilterFactory.DynamicContext dynamicContext) throws Exception {
        log.info("结算规则过滤-结束节点 {} outTradeNo:{}", requestParameter.getUserId(),
            requestParameter.getOutTradeNo());

        // 从上下文获取上游校验通过的拼团主单实体
        GroupBuyTeamEntity groupBuyTeamEntity = dynamicContext.getGroupBuyTeamEntity();

        // 返回非 null 结果对象，通知 BusinessLinkedList 结束链路执行
        return TradeSettlementRuleFilterBackEntity.builder()
            .teamId(groupBuyTeamEntity.getTeamId())
            .activityId(groupBuyTeamEntity.getActivityId())
            .targetCount(groupBuyTeamEntity.getTargetCount())
            .completeCount(groupBuyTeamEntity.getCompleteCount())
            .lockCount(groupBuyTeamEntity.getLockCount())
            .status(groupBuyTeamEntity.getStatus())
            .validStartTime(groupBuyTeamEntity.getValidStartTime())
            .validEndTime(groupBuyTeamEntity.getValidEndTime())
            .notifyUrl(groupBuyTeamEntity.getNotifyUrl())
            .notifyConfigVO(groupBuyTeamEntity.getNotifyConfigVO())
            .build();
    }

}
