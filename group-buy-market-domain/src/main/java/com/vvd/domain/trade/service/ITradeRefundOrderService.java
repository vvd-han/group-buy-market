package com.vvd.domain.trade.service;

import com.vvd.domain.activity.model.entity.UserGroupBuyOrderDetailEntity;
import com.vvd.domain.trade.model.entity.TradeRefundBehaviorEntity;
import com.vvd.domain.trade.model.entity.TradeRefundCommandEntity;
import com.vvd.domain.trade.model.valobj.TeamRefundSuccess;
import java.util.List;

/**
 * @author hanjiazhi
 * @description 拼团交易退单领域服务接口（承接逆向退单与异步库存恢复入口）
 * @create 2026/12/02 23:13
 */
public interface ITradeRefundOrderService {

    /**
     * 执行交易退单（经由 3 节点退单责任链完成数据加载、幂等校验与策略执行）
     *
     * @param tradeRefundCommandEntity 退单入参命令实体
     * @return 退单行为结果实体（SUCCESS / REPEAT / FAIL）
     * @throws Exception 执行异常
     */
    TradeRefundBehaviorEntity refundOrder(TradeRefundCommandEntity tradeRefundCommandEntity) throws Exception;

    /**
     * 消费退单成功消息后恢复拼团队伍锁单库存
     *
     * @param teamRefundSuccess 退单成功消息载荷
     * @throws Exception 执行异常
     */
    void restoreTeamLockStock(TeamRefundSuccess teamRefundSuccess) throws Exception;

    /**
     * 查询超时未支付的拼团订单列表（供超时自动退单 Job 分批处理）
     *
     * @return 超时未支付订单明细列表（单批上限 10 条）
     */
    List<UserGroupBuyOrderDetailEntity> queryTimeoutUnpaidOrderList();

}
