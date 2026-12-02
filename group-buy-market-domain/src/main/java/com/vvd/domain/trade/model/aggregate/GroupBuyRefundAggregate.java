package com.vvd.domain.trade.model.aggregate;

import com.vvd.domain.trade.model.entity.TradeRefundOrderEntity;
import com.vvd.domain.trade.model.valobj.GroupBuyProgressVO;
import com.vvd.types.enums.GroupBuyOrderEnumVO;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author hanjiazhi
 * @description 拼团退单聚合根（封装退单明细、进度扣减量与队伍目标状态）
 * @create 2026/12/02 12:56
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class GroupBuyRefundAggregate {

    /**
     * 交易退单实体
     */
    private TradeRefundOrderEntity tradeRefundOrderEntity;

    /**
     * 拼团进度变更值对象（负值表示扣减 lock_count / complete_count）
     */
    private GroupBuyProgressVO groupBuyProgress;

    /**
     * 拼团主单更新后的目标状态（成团退单场景使用）
     */
    private GroupBuyOrderEnumVO groupBuyOrderEnumVO;

    /**
     * 构建「未支付、未成团」退单聚合（仅扣减锁单量）
     *
     * @param tradeRefundOrderEntity 退单执行实体
     * @param lockCount              锁单变更量（如 -1）
     * @return 拼团退单聚合根
     */
    public static GroupBuyRefundAggregate buildUnpaid2RefundAggregate(TradeRefundOrderEntity tradeRefundOrderEntity,
        Integer lockCount) {
        GroupBuyRefundAggregate aggregate = new GroupBuyRefundAggregate();
        aggregate.setTradeRefundOrderEntity(tradeRefundOrderEntity);
        aggregate.setGroupBuyProgress(
            GroupBuyProgressVO.builder()
                .lockCount(lockCount)
                .build());
        return aggregate;
    }

    /**
     * 构建「已支付、未成团」退单聚合（同时扣减锁单量与完成量）
     *
     * @param tradeRefundOrderEntity 退单执行实体
     * @param lockCount              锁单变更量（如 -1）
     * @param completeCount          完成变更量（如 -1）
     * @return 拼团退单聚合根
     */
    public static GroupBuyRefundAggregate buildPaid2RefundAggregate(TradeRefundOrderEntity tradeRefundOrderEntity,
        Integer lockCount,
        Integer completeCount) {
        GroupBuyRefundAggregate aggregate = new GroupBuyRefundAggregate();
        aggregate.setTradeRefundOrderEntity(tradeRefundOrderEntity);
        aggregate.setGroupBuyProgress(
            GroupBuyProgressVO.builder()
                .lockCount(lockCount)
                .completeCount(completeCount)
                .build());
        return aggregate;
    }

    /**
     * 构建「已支付、已成团」退单聚合（扣减锁单量与完成量，并流转主单状态为 FAIL 或 COMPLETE_FAIL）
     *
     * @param tradeRefundOrderEntity 退单执行实体
     * @param lockCount              锁单变更量（如 -1）
     * @param completeCount          完成变更量（如 -1）
     * @param groupBuyOrderEnumVO    主单目标状态
     * @return 拼团退单聚合根
     */
    public static GroupBuyRefundAggregate buildPaidTeam2RefundAggregate(TradeRefundOrderEntity tradeRefundOrderEntity,
        Integer lockCount,
        Integer completeCount,
        GroupBuyOrderEnumVO groupBuyOrderEnumVO) {
        GroupBuyRefundAggregate aggregate = new GroupBuyRefundAggregate();
        aggregate.setTradeRefundOrderEntity(tradeRefundOrderEntity);
        aggregate.setGroupBuyProgress(
            GroupBuyProgressVO.builder()
                .lockCount(lockCount)
                .completeCount(completeCount)
                .build());
        aggregate.setGroupBuyOrderEnumVO(groupBuyOrderEnumVO);
        return aggregate;
    }

}
