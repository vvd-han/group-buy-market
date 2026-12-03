package com.vvd.domain.trade.service.refund;

import com.vvd.domain.activity.model.entity.UserGroupBuyOrderDetailEntity;
import com.vvd.domain.trade.adapter.repository.ITradeRepository;
import com.vvd.domain.trade.model.entity.TradeRefundBehaviorEntity;
import com.vvd.domain.trade.model.entity.TradeRefundCommandEntity;
import com.vvd.domain.trade.model.valobj.RefundTypeEnumVO;
import com.vvd.domain.trade.model.valobj.TeamRefundSuccess;
import com.vvd.domain.trade.service.ITradeRefundOrderService;
import com.vvd.domain.trade.service.refund.business.IRefundOrderStrategy;
import com.vvd.domain.trade.service.refund.factory.TradeRefundRuleFilterFactory;
import com.vvd.types.design.framework.link.model2.chain.BusinessLinkedList;
import java.util.List;
import java.util.Map;
import javax.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * @author hanjiazhi
 * @description 拼团交易退单领域服务实现（编排退单责任链与按退单类型分发库存恢复策略）
 * @create 2026/12/02 23:13
 */
@Slf4j
@Service
public class TradeRefundOrderService implements ITradeRefundOrderService {

    private final ITradeRepository repository;

    private final Map<String, IRefundOrderStrategy> refundOrderStrategyMap;

    public TradeRefundOrderService(ITradeRepository repository,
        Map<String, IRefundOrderStrategy> refundOrderStrategyMap) {
        this.repository = repository;
        this.refundOrderStrategyMap = refundOrderStrategyMap;
    }

    @Resource
    private BusinessLinkedList<TradeRefundCommandEntity, TradeRefundRuleFilterFactory.DynamicContext, TradeRefundBehaviorEntity> tradeRefundRuleFilter;

    /**
     * 触发退单规则过滤链执行完整退单流程
     *
     * @param tradeRefundCommandEntity 退单入参命令实体
     * @return 退单行为结果实体
     */
    @Override
    public TradeRefundBehaviorEntity refundOrder(TradeRefundCommandEntity tradeRefundCommandEntity) throws Exception {
        log.info("逆向流程，退单操作 userId:{} outTradeNo:{}",
            tradeRefundCommandEntity.getUserId(), tradeRefundCommandEntity.getOutTradeNo());
        return tradeRefundRuleFilter.apply(tradeRefundCommandEntity, new TradeRefundRuleFilterFactory.DynamicContext());
    }

    /**
     * 按 MQ 消息中的退单类型编码定位策略，执行对应的锁单库存恢复逻辑
     *
     * @param teamRefundSuccess 退单成功消息载荷
     */
    @Override
    public void restoreTeamLockStock(TeamRefundSuccess teamRefundSuccess) throws Exception {
        log.info("逆向流程，恢复锁单量 userId:{} activityId:{} teamId:{}",
            teamRefundSuccess.getUserId(), teamRefundSuccess.getActivityId(), teamRefundSuccess.getTeamId());

        // 根据退单类型反查策略：未成团退单需恢复锁单库存，已成团退单直接跳过
        RefundTypeEnumVO refundTypeEnumVO = RefundTypeEnumVO.getRefundTypeEnumVOByCode(teamRefundSuccess.getType());
        IRefundOrderStrategy refundOrderStrategy = refundOrderStrategyMap.get(refundTypeEnumVO.getStrategy());
        refundOrderStrategy.reverseStock(teamRefundSuccess);
    }

    @Override
    public List<UserGroupBuyOrderDetailEntity> queryTimeoutUnpaidOrderList() {
        log.info("扫描数据，超时组队未支付订单");
        return repository.queryTimeoutUnpaidOrderList();
    }

}
