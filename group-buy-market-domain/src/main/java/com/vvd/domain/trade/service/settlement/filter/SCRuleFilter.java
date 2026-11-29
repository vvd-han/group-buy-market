package com.vvd.domain.trade.service.settlement.filter;

import com.vvd.domain.trade.adapter.repository.ITradeRepository;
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
 * @description SC 渠道来源黑名单过滤节点（当签约渠道下架或异常时动态拦截结算记账）
 * @create 2026/11/29 17:15
 */
@Slf4j
@Service
public class SCRuleFilter implements
    ILogicHandler<TradeSettlementRuleCommandEntity, TradeSettlementRuleFilterFactory.DynamicContext, TradeSettlementRuleFilterBackEntity> {

    @Resource
    private ITradeRepository repository;

    /**
     * 校验当前请求的渠道来源是否在 DCC 黑名单中，命中则抛异常拦截
     *
     * @param requestParameter 结算规则命令入参
     * @param dynamicContext   结算责任链动态上下文
     * @return 返回 null 放行至下一节点；命中黑名单则抛出 E0105 异常
     */
    @Override
    public TradeSettlementRuleFilterBackEntity apply(TradeSettlementRuleCommandEntity requestParameter,
        TradeSettlementRuleFilterFactory.DynamicContext dynamicContext) throws Exception {
        log.info("结算规则过滤-渠道黑名单校验 {} outTradeNo:{}", requestParameter.getUserId(),
            requestParameter.getOutTradeNo());

        // 优先走内存级 DCC 黑名单判断，若渠道已下架则直接阻断，避免后续无效查库
        boolean intercept = repository.isSCBlackIntercept(requestParameter.getSource(), requestParameter.getChannel());
        if (intercept) {
            log.error("{}{} 渠道黑名单拦截", requestParameter.getSource(), requestParameter.getChannel());
            throw new AppException(ResponseCode.E0105);
        }

        return next(requestParameter, dynamicContext);
    }

}
