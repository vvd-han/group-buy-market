package com.vvd.domain.trade.service.refund.filter;

import com.vvd.domain.trade.model.entity.GroupBuyTeamEntity;
import com.vvd.domain.trade.model.entity.MarketPayOrderEntity;
import com.vvd.domain.trade.model.entity.TradeRefundBehaviorEntity;
import com.vvd.domain.trade.model.entity.TradeRefundCommandEntity;
import com.vvd.domain.trade.model.entity.TradeRefundOrderEntity;
import com.vvd.domain.trade.model.valobj.RefundTypeEnumVO;
import com.vvd.domain.trade.model.valobj.TradeOrderStatusEnumVO;
import com.vvd.domain.trade.service.refund.business.IRefundOrderStrategy;
import com.vvd.domain.trade.service.refund.factory.TradeRefundRuleFilterFactory;
import com.vvd.types.design.framework.link.model2.handler.ILogicHandler;
import com.vvd.types.enums.GroupBuyOrderEnumVO;
import java.util.Map;
import javax.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * @author hanjiazhi
 * @description 退单责任链策略分发执行节点（按队伍状态与订单状态组合路由至对应退单策略）
 * @create 2026/12/02 23:13
 */
@Slf4j
@Service
public class RefundOrderNodeFilter implements
    ILogicHandler<TradeRefundCommandEntity, TradeRefundRuleFilterFactory.DynamicContext, TradeRefundBehaviorEntity> {

    /**
     * Spring 自动收集所有 IRefundOrderStrategy 实现（key 为 @Service 指定的策略 Bean 名称）
     */
    @Resource
    private Map<String, IRefundOrderStrategy> refundOrderStrategyMap;

    /**
     * 根据上下文中的队伍状态和订单状态匹配具体退单策略并执行
     *
     * @param tradeRefundCommandEntity 退单入参命令
     * @param dynamicContext           退单责任链上下文
     * @return 退单成功行为结果实体
     */
    @Override
    public TradeRefundBehaviorEntity apply(TradeRefundCommandEntity tradeRefundCommandEntity,
        TradeRefundRuleFilterFactory.DynamicContext dynamicContext) throws Exception {
        log.info("逆向流程-退单操作，退单策略处理 userId:{} outTradeNo:{}",
            tradeRefundCommandEntity.getUserId(), tradeRefundCommandEntity.getOutTradeNo());

        // 1. 从上下文取出订单明细与拼团主单状态
        MarketPayOrderEntity marketPayOrderEntity = dynamicContext.getMarketPayOrderEntity();
        TradeOrderStatusEnumVO tradeOrderStatusEnumVO = marketPayOrderEntity.getTradeOrderStatusEnumVO();

        GroupBuyTeamEntity groupBuyTeamEntity = dynamicContext.getGroupBuyTeamEntity();
        GroupBuyOrderEnumVO groupBuyOrderEnumVO = groupBuyTeamEntity.getStatus();

        // 2. 通过枚举状态矩阵定位对应的退单策略 Bean
        RefundTypeEnumVO refundType = RefundTypeEnumVO.getRefundStrategy(groupBuyOrderEnumVO, tradeOrderStatusEnumVO);
        IRefundOrderStrategy refundOrderStrategy = refundOrderStrategyMap.get(refundType.getStrategy());

        // 3. 执行退单事务与异步通知
        refundOrderStrategy.refundOrder(TradeRefundOrderEntity.builder()
            .userId(tradeRefundCommandEntity.getUserId())
            .orderId(marketPayOrderEntity.getOrderId())
            .teamId(marketPayOrderEntity.getTeamId())
            .activityId(groupBuyTeamEntity.getActivityId())
            .outTradeNo(tradeRefundCommandEntity.getOutTradeNo())
            .build());

        return TradeRefundBehaviorEntity.builder()
            .userId(tradeRefundCommandEntity.getUserId())
            .orderId(marketPayOrderEntity.getOrderId())
            .teamId(marketPayOrderEntity.getTeamId())
            .tradeRefundBehaviorEnum(TradeRefundBehaviorEntity.TradeRefundBehaviorEnum.SUCCESS)
            .build();
    }

}
