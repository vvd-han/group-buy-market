package com.vvd.domain.trade.service.refund.business;

import com.vvd.domain.trade.model.entity.TradeRefundOrderEntity;
import com.vvd.domain.trade.model.valobj.TeamRefundSuccess;

/**
 * @author hanjiazhi
 * @description 退单策略统一接口（按拼团状态与支付状态分发不同退单与库存恢复逻辑）
 * @create 2026/12/02 22:08
 */
public interface IRefundOrderStrategy {

    /**
     * 执行退单落库与异步通知
     *
     * @param tradeRefundOrderEntity 退单执行实体
     * @throws Exception 执行异常
     */
    void refundOrder(TradeRefundOrderEntity tradeRefundOrderEntity) throws Exception;

    /**
     * 退单成功后恢复队伍锁单库存（由 Day 6 退单 MQ 消费端触发）
     *
     * @param teamRefundSuccess 退单成功消息载荷
     * @throws Exception 执行异常
     */
    void reverseStock(TeamRefundSuccess teamRefundSuccess) throws Exception;

}
