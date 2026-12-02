package com.vvd.domain.trade.service.refund.filter;

import com.vvd.domain.trade.adapter.repository.ITradeRepository;
import com.vvd.domain.trade.model.entity.GroupBuyTeamEntity;
import com.vvd.domain.trade.model.entity.MarketPayOrderEntity;
import com.vvd.domain.trade.model.entity.TradeRefundBehaviorEntity;
import com.vvd.domain.trade.model.entity.TradeRefundCommandEntity;
import com.vvd.domain.trade.service.refund.factory.TradeRefundRuleFilterFactory;
import com.vvd.types.design.framework.link.model2.handler.ILogicHandler;
import com.vvd.types.enums.ResponseCode;
import com.vvd.types.exception.AppException;
import javax.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * @author hanjiazhi
 * @description 退单责任链数据加载节点（查询外部交易单明细与所属拼团队伍快照并写入上下文）
 * @create 2026/12/02 23:13
 */
@Slf4j
@Service
public class DataNodeFilter implements
    ILogicHandler<TradeRefundCommandEntity, TradeRefundRuleFilterFactory.DynamicContext, TradeRefundBehaviorEntity> {

    @Resource
    private ITradeRepository repository;

    /**
     * 加载退单所需的订单明细与拼团主单并写入动态上下文
     *
     * @param tradeRefundCommandEntity 退单入参命令
     * @param dynamicContext           退单责任链上下文
     * @return 放行返回 null 进入下一节点；查无记录抛出 E0104 异常
     */
    @Override
    public TradeRefundBehaviorEntity apply(TradeRefundCommandEntity tradeRefundCommandEntity,
        TradeRefundRuleFilterFactory.DynamicContext dynamicContext) throws Exception {
        log.info("逆向流程-退单操作，数据加载节点 userId:{} outTradeNo:{}",
            tradeRefundCommandEntity.getUserId(), tradeRefundCommandEntity.getOutTradeNo());

        // 1. 按全状态查询外部交易单（需覆盖 CREATE/COMPLETE/CLOSE，供后续幂等判断与策略路由）
        MarketPayOrderEntity marketPayOrderEntity = repository.queryMarketPayOrderEntityByOutTradeNoForRefund(
            tradeRefundCommandEntity.getUserId(), tradeRefundCommandEntity.getOutTradeNo());
        if (null == marketPayOrderEntity) {
            log.warn("逆向流程-退单操作，未查询到交易订单记录 userId:{} outTradeNo:{}",
                tradeRefundCommandEntity.getUserId(), tradeRefundCommandEntity.getOutTradeNo());
            throw new AppException(ResponseCode.E0104);
        }

        // 2. 查询拼团主单状态与进度
        String teamId = marketPayOrderEntity.getTeamId();
        GroupBuyTeamEntity groupBuyTeamEntity = repository.queryGroupBuyTeamByTeamId(teamId);
        if (null == groupBuyTeamEntity) {
            log.warn("逆向流程-退单操作，未查询到拼团主单记录 userId:{} teamId:{}",
                tradeRefundCommandEntity.getUserId(), teamId);
            throw new AppException(ResponseCode.E0104);
        }

        // 3. 写入上下文供下游节点复用，避免重复查库
        dynamicContext.setMarketPayOrderEntity(marketPayOrderEntity);
        dynamicContext.setGroupBuyTeamEntity(groupBuyTeamEntity);

        return next(tradeRefundCommandEntity, dynamicContext);
    }

}
