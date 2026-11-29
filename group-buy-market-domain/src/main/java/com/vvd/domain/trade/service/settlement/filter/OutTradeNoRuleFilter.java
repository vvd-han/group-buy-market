package com.vvd.domain.trade.service.settlement.filter;

import com.vvd.domain.trade.adapter.repository.ITradeRepository;
import com.vvd.domain.trade.model.entity.MarketPayOrderEntity;
import com.vvd.domain.trade.model.entity.TradeSettlementRuleCommandEntity;
import com.vvd.domain.trade.model.entity.TradeSettlementRuleFilterBackEntity;
import com.vvd.domain.trade.service.settlement.factory.TradeSettlementRuleFilterFactory;
import com.vvd.types.design.framework.link.model2.handler.ILogicHandler;
import com.vvd.types.enums.ResponseCode;
import com.vvd.types.exception.AppException;
import javax.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * @author hanjiazhi
 * @description 外部交易单号有效性过滤节点（校验锁单是否存在且处于未支付锁定状态）
 * @create 2026/11/29 17:15
 */
@Slf4j
@Service
public class OutTradeNoRuleFilter implements
    ILogicHandler<TradeSettlementRuleCommandEntity, TradeSettlementRuleFilterFactory.DynamicContext, TradeSettlementRuleFilterBackEntity> {

    @Resource
    private ITradeRepository repository;

    /**
     * 查询用户对应外部单号的未支付锁单记录，查不到则拦截，查到则写入上下文放行
     *
     * @param requestParameter 结算规则命令入参
     * @param dynamicContext   结算责任链动态上下文
     * @return 返回 null 放行至下一节点；不存在有效锁单则抛出 E0104 异常
     */
    @Override
    public TradeSettlementRuleFilterBackEntity apply(TradeSettlementRuleCommandEntity requestParameter,
        TradeSettlementRuleFilterFactory.DynamicContext dynamicContext) throws Exception {
        log.info("结算规则过滤-外部单号校验 {} outTradeNo:{}", requestParameter.getUserId(),
            requestParameter.getOutTradeNo());

        // 查询处于 status = 0（初始锁定）的预购订单；若已完成或已退单则查不到，天然起到防重复结算保护
        MarketPayOrderEntity marketPayOrderEntity = repository.queryMarketPayOrderEntityByOutTradeNo(
            requestParameter.getUserId(), requestParameter.getOutTradeNo());
        if (null == marketPayOrderEntity) {
            log.error("不存在的外部交易单号或用户已退单，不需要做支付订单结算:{} outTradeNo:{}",
                requestParameter.getUserId(), requestParameter.getOutTradeNo());
            throw new AppException(ResponseCode.E0104);
        }

        // 将锁单记录存入上下文，供下一节点通过 teamId 查询拼团主单
        dynamicContext.setMarketPayOrderEntity(marketPayOrderEntity);

        return next(requestParameter, dynamicContext);
    }

}
