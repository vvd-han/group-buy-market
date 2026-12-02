package com.vvd.domain.trade.model.valobj;

import com.vvd.types.enums.GroupBuyOrderEnumVO;
import java.util.Arrays;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * @author hanjiazhi
 * @description 退单类型枚举（封装队伍状态与订单状态的组合匹配及策略 Bean 路由）
 * @create 2026/12/02 12:56
 */
@Getter
@AllArgsConstructor
@NoArgsConstructor
public enum RefundTypeEnumVO {

    UNPAID_UNLOCK("unpaid_unlock", "unpaid2RefundStrategy", "未支付，未成团") {
        @Override
        public boolean matches(GroupBuyOrderEnumVO groupBuyOrderEnumVO, TradeOrderStatusEnumVO tradeOrderStatusEnumVO) {
            return GroupBuyOrderEnumVO.PROGRESS.equals(groupBuyOrderEnumVO)
                && TradeOrderStatusEnumVO.CREATE.equals(tradeOrderStatusEnumVO);
        }
    },

    PAID_UNFORMED("paid_unformed", "paid2RefundStrategy", "已支付，未成团") {
        @Override
        public boolean matches(GroupBuyOrderEnumVO groupBuyOrderEnumVO, TradeOrderStatusEnumVO tradeOrderStatusEnumVO) {
            return GroupBuyOrderEnumVO.PROGRESS.equals(groupBuyOrderEnumVO)
                && TradeOrderStatusEnumVO.COMPLETE.equals(tradeOrderStatusEnumVO);
        }
    },

    PAID_FORMED("paid_formed", "paidTeam2RefundStrategy", "已支付，已成团") {
        @Override
        public boolean matches(GroupBuyOrderEnumVO groupBuyOrderEnumVO, TradeOrderStatusEnumVO tradeOrderStatusEnumVO) {
            // 已成团(1)和已成团但此前已有他人退单(3)都按成团退单处理
            return (GroupBuyOrderEnumVO.COMPLETE.equals(groupBuyOrderEnumVO)
                || GroupBuyOrderEnumVO.COMPLETE_FAIL.equals(groupBuyOrderEnumVO))
                && TradeOrderStatusEnumVO.COMPLETE.equals(tradeOrderStatusEnumVO);
        }
    },
    ;

    /**
     * 退单类型编码
     */
    private String code;

    /**
     * 对应的退单策略 Spring Bean 名称
     */
    private String strategy;

    /**
     * 退单类型中文说明
     */
    private String info;

    /**
     * 判断当前退单枚举是否匹配给定的拼团状态和交易单状态
     *
     * @param groupBuyOrderEnumVO    拼团主单状态
     * @param tradeOrderStatusEnumVO 个人交易明细状态
     * @return 是否匹配
     */
    public abstract boolean matches(GroupBuyOrderEnumVO groupBuyOrderEnumVO,
        TradeOrderStatusEnumVO tradeOrderStatusEnumVO);

    /**
     * 根据拼团主单状态与订单状态匹配对应的退单策略枚举
     *
     * @param groupBuyOrderEnumVO    拼团主单状态
     * @param tradeOrderStatusEnumVO 个人交易明细状态
     * @return 匹配到的退单类型枚举
     */
    public static RefundTypeEnumVO getRefundStrategy(GroupBuyOrderEnumVO groupBuyOrderEnumVO,
        TradeOrderStatusEnumVO tradeOrderStatusEnumVO) {
        return Arrays.stream(values())
            .filter(refundType -> refundType.matches(groupBuyOrderEnumVO, tradeOrderStatusEnumVO))
            .findFirst()
            .orElseThrow(() -> new RuntimeException(
                "不支持的退款状态组合: groupBuyOrderStatus=" + groupBuyOrderEnumVO
                    + ", tradeOrderStatus=" + tradeOrderStatusEnumVO));
    }

    /**
     * 按编码反查退单类型枚举（用于 MQ 消费端路由库存恢复策略）
     *
     * @param code 退单类型编码
     * @return 退单类型枚举
     */
    public static RefundTypeEnumVO getRefundTypeEnumVOByCode(String code) {
        switch (code) {
            case "unpaid_unlock":
                return UNPAID_UNLOCK;
            case "paid_unformed":
                return PAID_UNFORMED;
            case "paid_formed":
                return PAID_FORMED;
            default:
                throw new RuntimeException("退单类型枚举值不存在: " + code);
        }
    }

}
