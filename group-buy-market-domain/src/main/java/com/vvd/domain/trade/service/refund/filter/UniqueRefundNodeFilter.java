package com.vvd.domain.trade.service.refund.filter;

import com.vvd.domain.trade.model.entity.MarketPayOrderEntity;
import com.vvd.domain.trade.model.entity.TradeRefundBehaviorEntity;
import com.vvd.domain.trade.model.entity.TradeRefundCommandEntity;
import com.vvd.domain.trade.model.valobj.TradeOrderStatusEnumVO;
import com.vvd.domain.trade.service.refund.factory.TradeRefundRuleFilterFactory;
import com.vvd.types.design.framework.link.model2.handler.ILogicHandler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * @author hanjiazhi
 * @description 退单责任链重复退单幂等检查节点（已关闭订单直接短路返回 REPEAT）
 * @create 2026/12/02 23:13
 */
@Slf4j
@Service
public class UniqueRefundNodeFilter implements
    ILogicHandler<TradeRefundCommandEntity, TradeRefundRuleFilterFactory.DynamicContext, TradeRefundBehaviorEntity> {

    /**
     * 检查订单是否已经处于 CLOSE 退单完成状态，若是则直接返回幂等结果 REPEAT
     *
     * @param tradeRefundCommandEntity 退单入参命令
     * @param dynamicContext           退单责任链上下文
     * @return 已退单返回 REPEAT 行为结果；否则放行至退单策略节点
     */
    @Override
    public TradeRefundBehaviorEntity apply(TradeRefundCommandEntity tradeRefundCommandEntity,
        TradeRefundRuleFilterFactory.DynamicContext dynamicContext) throws Exception {
        log.info("逆向流程-退单操作，重复退单检查 userId:{} outTradeNo:{}",
            tradeRefundCommandEntity.getUserId(), tradeRefundCommandEntity.getOutTradeNo());

        MarketPayOrderEntity marketPayOrderEntity = dynamicContext.getMarketPayOrderEntity();
        TradeOrderStatusEnumVO tradeOrderStatusEnumVO = marketPayOrderEntity.getTradeOrderStatusEnumVO();

        // 幂等拦截：订单已为 CLOSE(2) 表示此前已完成退单，直接返回 REPEAT 避免重复扣减拼团进度
        if (TradeOrderStatusEnumVO.CLOSE.equals(tradeOrderStatusEnumVO)) {
            log.info("逆向流程-退单操作(幂等-重复退单) userId:{} outTradeNo:{}",
                tradeRefundCommandEntity.getUserId(), tradeRefundCommandEntity.getOutTradeNo());
            return TradeRefundBehaviorEntity.builder()
                .userId(tradeRefundCommandEntity.getUserId())
                .orderId(marketPayOrderEntity.getOrderId())
                .teamId(marketPayOrderEntity.getTeamId())
                .tradeRefundBehaviorEnum(TradeRefundBehaviorEntity.TradeRefundBehaviorEnum.REPEAT)
                .build();
        }

        return next(tradeRefundCommandEntity, dynamicContext);
    }

}
