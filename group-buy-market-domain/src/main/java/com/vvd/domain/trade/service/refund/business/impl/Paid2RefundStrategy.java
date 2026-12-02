package com.vvd.domain.trade.service.refund.business.impl;

import com.vvd.domain.trade.model.aggregate.GroupBuyRefundAggregate;
import com.vvd.domain.trade.model.entity.NotifyTaskEntity;
import com.vvd.domain.trade.model.entity.TradeRefundOrderEntity;
import com.vvd.domain.trade.model.valobj.TeamRefundSuccess;
import com.vvd.domain.trade.service.refund.business.AbstractRefundOrderStrategy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * @author hanjiazhi
 * @description 已支付且未成团退单策略（同时扣减锁单量 -1 与完成量 -1，明细置为关闭并异步触发退单消息）
 * @create 2026/12/02 22:08
 */
@Slf4j
@Service("paid2RefundStrategy")
public class Paid2RefundStrategy extends AbstractRefundOrderStrategy {

    /**
     * 执行已支付未成团退单：扣减主单 lock_count(-1) 和 complete_count(-1) 并异步推送退单通知
     *
     * @param tradeRefundOrderEntity 退单执行实体
     */
    @Override
    public void refundOrder(TradeRefundOrderEntity tradeRefundOrderEntity) throws Exception {
        log.info("退单；已支付，未成团 userId:{} teamId:{} orderId:{}",
            tradeRefundOrderEntity.getUserId(), tradeRefundOrderEntity.getTeamId(),
            tradeRefundOrderEntity.getOrderId());

        // 1. 事务落库：订单明细置 CLOSE，主单锁单量与完成量各 -1，并写入本地退单回调任务
        NotifyTaskEntity notifyTaskEntity = repository.paid2Refund(
            GroupBuyRefundAggregate.buildPaid2RefundAggregate(tradeRefundOrderEntity, -1, -1));

        // 2. 异步触发 MQ 通知（用于下游退款联动与后续 Redis 锁单库存恢复）
        sendRefundNotifyMessage(notifyTaskEntity, "已支付，未成团");
    }

    @Override
    public void reverseStock(TeamRefundSuccess teamRefundSuccess) throws Exception {
        doReverseStock(teamRefundSuccess, "已支付，未成团，有锁单记录需恢复锁单库存");
    }

}
