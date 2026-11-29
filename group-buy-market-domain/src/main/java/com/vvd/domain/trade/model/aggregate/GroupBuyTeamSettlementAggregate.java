package com.vvd.domain.trade.model.aggregate;

import com.vvd.domain.trade.model.entity.GroupBuyTeamEntity;
import com.vvd.domain.trade.model.entity.TradePaySuccessEntity;
import com.vvd.domain.trade.model.entity.UserEntity;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author hanjiazhi
 * @description 拼团组队结算聚合对象（聚合用户信息、拼团主单与支付成功凭证，供仓储层原子结算落库）
 * @create 2026/11/29 16:48
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class GroupBuyTeamSettlementAggregate {

    /**
     * 用户实体对象
     */
    private UserEntity userEntity;
    /**
     * 拼团组队实体对象
     */
    private GroupBuyTeamEntity groupBuyTeamEntity;
    /**
     * 支付成功交易实体对象
     */
    private TradePaySuccessEntity tradePaySuccessEntity;

}
