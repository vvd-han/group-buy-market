package com.vvd.domain.trade.service;

import com.vvd.domain.trade.model.entity.TradePaySettlementEntity;
import com.vvd.domain.trade.model.entity.TradePaySuccessEntity;

/**
 * @author hanjiazhi
 * @description 拼团交易结算服务接口
 * @create 2026/11/29 17:15
 */
public interface ITradeSettlementOrderService {

    /**
     * 营销支付订单结算（校验结算规则后更新订单与拼团成团进度，满员时写入回调通知任务）
     *
     * @param tradePaySuccessEntity 支付成功交易通知实体
     * @return 结算结果实体
     * @throws Exception 规则校验或执行异常
     */
    TradePaySettlementEntity settlementMarketPayOrder(TradePaySuccessEntity tradePaySuccessEntity) throws Exception;

}
