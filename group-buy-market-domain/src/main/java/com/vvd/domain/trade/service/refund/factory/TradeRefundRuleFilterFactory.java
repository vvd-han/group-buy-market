package com.vvd.domain.trade.service.refund.factory;

import com.vvd.domain.trade.model.entity.GroupBuyTeamEntity;
import com.vvd.domain.trade.model.entity.MarketPayOrderEntity;
import com.vvd.domain.trade.model.entity.TradeRefundBehaviorEntity;
import com.vvd.domain.trade.model.entity.TradeRefundCommandEntity;
import com.vvd.domain.trade.service.refund.filter.DataNodeFilter;
import com.vvd.domain.trade.service.refund.filter.RefundOrderNodeFilter;
import com.vvd.domain.trade.service.refund.filter.UniqueRefundNodeFilter;
import com.vvd.types.design.framework.link.model2.LinkArmory;
import com.vvd.types.design.framework.link.model2.chain.BusinessLinkedList;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Service;

/**
 * @author hanjiazhi
 * @description 交易退单规则过滤工厂（装配3节点退单责任链并定义节点共享上下文）
 * @create 2026/12/02 23:13
 */
@Slf4j
@Service
public class TradeRefundRuleFilterFactory {

    /**
     * 装配退单规则过滤链：数据加载节点 -> 重复退单幂等检查节点 -> 退单策略分发执行节点
     *
     * @param dataNodeFilter         数据加载节点
     * @param uniqueRefundNodeFilter 重复退单幂等检查节点
     * @param refundOrderNodeFilter  退单策略分发执行节点
     * @return 装配完成的退单责任链对象
     */
    @Bean("tradeRefundRuleFilter")
    public BusinessLinkedList<TradeRefundCommandEntity, TradeRefundRuleFilterFactory.DynamicContext, TradeRefundBehaviorEntity> tradeRefundRuleFilter(
        DataNodeFilter dataNodeFilter,
        UniqueRefundNodeFilter uniqueRefundNodeFilter,
        RefundOrderNodeFilter refundOrderNodeFilter) {
        LinkArmory<TradeRefundCommandEntity, TradeRefundRuleFilterFactory.DynamicContext, TradeRefundBehaviorEntity> linkArmory =
            new LinkArmory<>("退单规则过滤链",
                dataNodeFilter,
                uniqueRefundNodeFilter,
                refundOrderNodeFilter);
        return linkArmory.getLogicLink();
    }

    /**
     * @author hanjiazhi
     * @description 退单责任链动态上下文（在同一次退单请求的各过滤节点之间传递订单与队伍快照）
     * @create 2026/12/02 23:13
     */
    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class DynamicContext {

        /**
         * 拼团预购订单实体（由 DataNodeFilter 加载）
         */
        private MarketPayOrderEntity marketPayOrderEntity;

        /**
         * 拼团组队主单实体（由 DataNodeFilter 加载）
         */
        private GroupBuyTeamEntity groupBuyTeamEntity;

    }

}
