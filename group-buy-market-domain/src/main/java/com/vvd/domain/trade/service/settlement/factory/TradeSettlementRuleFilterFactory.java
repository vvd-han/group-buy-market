package com.vvd.domain.trade.service.settlement.factory;

import com.vvd.domain.trade.model.entity.GroupBuyTeamEntity;
import com.vvd.domain.trade.model.entity.MarketPayOrderEntity;
import com.vvd.domain.trade.model.entity.TradeSettlementRuleCommandEntity;
import com.vvd.domain.trade.model.entity.TradeSettlementRuleFilterBackEntity;
import com.vvd.domain.trade.service.settlement.filter.EndRuleFilter;
import com.vvd.domain.trade.service.settlement.filter.OutTradeNoRuleFilter;
import com.vvd.domain.trade.service.settlement.filter.SCRuleFilter;
import com.vvd.domain.trade.service.settlement.filter.SettableRuleFilter;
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
 * @description 交易结算规则过滤工厂（装配4节点结算责任链并定义节点共享上下文）
 * @create 2026/11/29 17:15
 */
@Slf4j
@Service
public class TradeSettlementRuleFilterFactory {

    /**
     * 装配交易结算规则责任链并注册为 Spring Bean 执行顺序：1. 渠道黑名单校验 -> 2. 外部锁单有效性校验 -> 3. 拼团有效期校验 -> 4. 封装返回
     *
     * @param scRuleFilter         渠道黑名单过滤节点
     * @param outTradeNoRuleFilter 外部交易单号校验节点
     * @param settableRuleFilter   拼团有效时间窗校验节点
     * @param endRuleFilter        链尾封装返回节点
     * @return 装配好的结算责任链对象
     */
    @Bean("tradeSettlementRuleFilter")
    public BusinessLinkedList<TradeSettlementRuleCommandEntity, TradeSettlementRuleFilterFactory.DynamicContext, TradeSettlementRuleFilterBackEntity> tradeSettlementRuleFilter(
        SCRuleFilter scRuleFilter,
        OutTradeNoRuleFilter outTradeNoRuleFilter,
        SettableRuleFilter settableRuleFilter,
        EndRuleFilter endRuleFilter) {
        // 按由轻到重顺序串联节点：先走内存级黑名单校验，再查锁单明细与拼团主单，最后统一封包返回
        LinkArmory<TradeSettlementRuleCommandEntity, TradeSettlementRuleFilterFactory.DynamicContext, TradeSettlementRuleFilterBackEntity> linkArmory =
            new LinkArmory<>("交易结算规则过滤链", scRuleFilter, outTradeNoRuleFilter, settableRuleFilter,
                endRuleFilter);

        return linkArmory.getLogicLink();
    }

    /**
     * @author hanjiazhi
     * @description 结算责任链动态上下文（在同一次结算请求的各过滤节点之间传递查出的领域实体）
     * @create 2026/11/29 17:15
     */
    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class DynamicContext {

        /**
         * 订单营销实体对象（由 OutTradeNoRuleFilter 查出写入，供下游获取 teamId）
         */
        private MarketPayOrderEntity marketPayOrderEntity;

        /**
         * 拼团组队实体对象（由 SettableRuleFilter 查出写入，供 EndRuleFilter 封装返回）
         */
        private GroupBuyTeamEntity groupBuyTeamEntity;

    }

}
