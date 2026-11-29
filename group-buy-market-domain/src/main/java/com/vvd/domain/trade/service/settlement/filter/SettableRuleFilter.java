package com.vvd.domain.trade.service.settlement.filter;

import com.vvd.domain.trade.adapter.repository.ITradeRepository;
import com.vvd.domain.trade.model.entity.GroupBuyTeamEntity;
import com.vvd.domain.trade.model.entity.MarketPayOrderEntity;
import com.vvd.domain.trade.model.entity.TradeSettlementRuleCommandEntity;
import com.vvd.domain.trade.model.entity.TradeSettlementRuleFilterBackEntity;
import com.vvd.domain.trade.service.settlement.factory.TradeSettlementRuleFilterFactory;
import com.vvd.types.design.framework.link.model2.handler.ILogicHandler;
import com.vvd.types.enums.ResponseCode;
import com.vvd.types.exception.AppException;
import java.util.Date;
import javax.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * @author hanjiazhi
 * @description 可结算时间窗规则过滤节点（校验外部支付时间是否在拼团有效截止时间之前）
 * @create 2026/11/29 17:15
 */
@Slf4j
@Service
public class SettableRuleFilter implements
    ILogicHandler<TradeSettlementRuleCommandEntity, TradeSettlementRuleFilterFactory.DynamicContext, TradeSettlementRuleFilterBackEntity> {

    @Resource
    private ITradeRepository repository;

    /**
     * 查询拼团主单并校验支付完成时间未超过拼团截止时间，通过后将主单写入上下文
     *
     * @param requestParameter 结算规则命令入参（包含外部支付时间 outTradeTime）
     * @param dynamicContext   结算责任链动态上下文
     * @return 返回 null 放行至链尾封装节点；超时则抛出 E0106 异常
     */
    @Override
    public TradeSettlementRuleFilterBackEntity apply(TradeSettlementRuleCommandEntity requestParameter,
        TradeSettlementRuleFilterFactory.DynamicContext dynamicContext) throws Exception {
        log.info("结算规则过滤-有效时间校验 {} outTradeNo:{}", requestParameter.getUserId(),
            requestParameter.getOutTradeNo());

        // 从上游节点存入的上下文中取出锁单记录，拿到所属拼团ID
        MarketPayOrderEntity marketPayOrderEntity = dynamicContext.getMarketPayOrderEntity();

        // 查询拼团主单信息
        GroupBuyTeamEntity groupBuyTeamEntity = repository.queryGroupBuyTeamByTeamId(marketPayOrderEntity.getTeamId());
        if (null == groupBuyTeamEntity) {
            log.error("拼团组队记录不存在 teamId:{}", marketPayOrderEntity.getTeamId());
            throw new AppException(ResponseCode.E0104);
        }

        // 外部支付完成时间必须严格早于拼团有效结束时间，防止超时的慢支付强行算入已失效的团
        Date outTradeTime = requestParameter.getOutTradeTime();
        if (null == outTradeTime || !outTradeTime.before(groupBuyTeamEntity.getValidEndTime())) {
            log.error("订单交易时间不在拼团有效时间范围内 teamId:{} outTradeTime:{} validEndTime:{}",
                groupBuyTeamEntity.getTeamId(), outTradeTime, groupBuyTeamEntity.getValidEndTime());
            throw new AppException(ResponseCode.E0106);
        }

        // 将校验通过的拼团主单存入上下文，供 EndRuleFilter 统一封装返回
        dynamicContext.setGroupBuyTeamEntity(groupBuyTeamEntity);

        return next(requestParameter, dynamicContext);
    }

}
