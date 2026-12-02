package com.vvd.domain.trade.service.refund.business.impl;

import com.vvd.domain.trade.model.aggregate.GroupBuyRefundAggregate;
import com.vvd.domain.trade.model.entity.GroupBuyTeamEntity;
import com.vvd.domain.trade.model.entity.NotifyTaskEntity;
import com.vvd.domain.trade.model.entity.TradeRefundOrderEntity;
import com.vvd.domain.trade.model.valobj.TeamRefundSuccess;
import com.vvd.domain.trade.service.refund.business.AbstractRefundOrderStrategy;
import com.vvd.types.enums.GroupBuyOrderEnumVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * @author hanjiazhi
 * @description 已支付且已成团退单策略（扣减锁单与完成量，按剩余有效人数流转主单为 FAIL 或 COMPLETE_FAIL）
 * @create 2026/12/02 22:08
 */
@Slf4j
@Service("paidTeam2RefundStrategy")
public class PaidTeam2RefundStrategy extends AbstractRefundOrderStrategy {

    /**
     * 执行已支付已成团退单：判断是否为团内最后一笔有效单，落库更新主单状态并异步推送退单通知
     *
     * @param tradeRefundOrderEntity 退单执行实体
     */
    @Override
    public void refundOrder(TradeRefundOrderEntity tradeRefundOrderEntity) {
        log.info("退单；已支付，已成团 userId:{} teamId:{} orderId:{}",
            tradeRefundOrderEntity.getUserId(), tradeRefundOrderEntity.getTeamId(),
            tradeRefundOrderEntity.getOrderId());

        // 查询队伍当前完成人数，判断退完本单后整团是否彻底失败
        GroupBuyTeamEntity groupBuyTeamEntity = repository.queryGroupBuyTeamByTeamId(
            tradeRefundOrderEntity.getTeamId());
        Integer completeCount = groupBuyTeamEntity.getCompleteCount();

        // 最后一笔有效单也退单时主单置 FAIL(2)，否则置 COMPLETE_FAIL(3) 表示成团但含退单
        GroupBuyOrderEnumVO groupBuyOrderEnumVO =
            (null != completeCount && 1 == completeCount) ? GroupBuyOrderEnumVO.FAIL
                : GroupBuyOrderEnumVO.COMPLETE_FAIL;

        // 1. 事务落库：订单明细置 CLOSE，主单扣减进度并更新状态，写入本地退单回调任务
        NotifyTaskEntity notifyTaskEntity = repository.paidTeam2Refund(
            GroupBuyRefundAggregate.buildPaidTeam2RefundAggregate(
                tradeRefundOrderEntity, -1, -1, groupBuyOrderEnumVO));

        // 2. 异步触发 MQ 通知
        sendRefundNotifyMessage(notifyTaskEntity, "已支付，已成团");
    }

    @Override
    public void reverseStock(TeamRefundSuccess teamRefundSuccess) throws Exception {
        // 已成团队伍已经结束拼团，不再允许新用户参团，因此无需恢复锁单库存
        log.info("退单；已支付、已成团，队伍已结束，无需恢复锁单量 userId:{} activityId:{} teamId:{}",
            teamRefundSuccess.getUserId(), teamRefundSuccess.getActivityId(), teamRefundSuccess.getTeamId());
    }

}
