package com.vvd.test.domain.trade;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import com.alibaba.fastjson.JSON;
import com.vvd.domain.trade.adapter.repository.ITradeRepository;
import com.vvd.domain.trade.model.entity.GroupBuyTeamEntity;
import com.vvd.domain.trade.model.entity.MarketPayOrderEntity;
import com.vvd.domain.trade.model.entity.PayActivityEntity;
import com.vvd.domain.trade.model.entity.PayDiscountEntity;
import com.vvd.domain.trade.model.entity.TradePaySuccessEntity;
import com.vvd.domain.trade.model.entity.TradeRefundBehaviorEntity;
import com.vvd.domain.trade.model.entity.TradeRefundCommandEntity;
import com.vvd.domain.trade.model.entity.UserEntity;
import com.vvd.domain.trade.model.valobj.TradeOrderStatusEnumVO;
import com.vvd.domain.trade.service.ITradeLockOrderService;
import com.vvd.domain.trade.service.ITradeRefundOrderService;
import com.vvd.domain.trade.service.ITradeSettlementOrderService;
import com.vvd.types.enums.GroupBuyOrderEnumVO;
import java.math.BigDecimal;
import java.util.Date;
import javax.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.RandomStringUtils;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.junit4.SpringRunner;

/**
 * @author hanjiazhi
 * @description 拼团逆向退单全链路集成测试（验证未支付未成团、已支付未成团、已支付已成团 3 大退单策略及幂等防重）
 * @create 2026/12/02 23:20
 */
@Slf4j
@RunWith(SpringRunner.class)
@SpringBootTest
public class TradeRefundOrderServiceTest {

    @Resource
    private ITradeLockOrderService tradeLockOrderService;

    @Resource
    private ITradeSettlementOrderService tradeSettlementOrderService;

    @Resource
    private ITradeRefundOrderService tradeRefundOrderService;

    @Resource
    private ITradeRepository tradeRepository;

    /**
     * 集成测试一：未成团场景覆盖（未支付退单 + 重复退单幂等 + 已支付未成团退单）
     */
    @Test
    public void test_unformed_unpaid_and_paid_refund_with_idempotency() throws Exception {
        String suffix = RandomStringUtils.randomNumeric(5);
        String user1 = "rf_u1_" + suffix;
        String user2 = "rf_u2_" + suffix;
        String outTradeNo1 = "RF" + RandomStringUtils.randomNumeric(10);
        String outTradeNo2 = "RF" + RandomStringUtils.randomNumeric(10);

        // 1. user1 开 3 人团，user2 参团（此时 team: status=0, lock=2, complete=0）
        MarketPayOrderEntity order1 = lockOrder(user1, null, outTradeNo1, 3);
        String teamId = order1.getTeamId();
        lockOrder(user2, teamId, outTradeNo2, 3);

        // 2. 场景一（未支付、未成团）：user2 退单 -> lock: 2->1, complete: 0, order2: CLOSE
        TradeRefundBehaviorEntity unpaidRes = tradeRefundOrderService.refundOrder(TradeRefundCommandEntity.builder()
            .userId(user2).outTradeNo(outTradeNo2).source("s01").channel("c01").build());
        log.info("未支付未成团退单结果: {}", JSON.toJSONString(unpaidRes));
        assertEquals(TradeRefundBehaviorEntity.TradeRefundBehaviorEnum.SUCCESS, unpaidRes.getTradeRefundBehaviorEnum());

        GroupBuyTeamEntity teamAfterUnpaid = tradeRepository.queryGroupBuyTeamByTeamId(teamId);
        assertEquals(Integer.valueOf(1), teamAfterUnpaid.getLockCount());
        assertEquals(Integer.valueOf(0), teamAfterUnpaid.getCompleteCount());
        assertEquals(GroupBuyOrderEnumVO.PROGRESS, teamAfterUnpaid.getStatus());

        MarketPayOrderEntity closedOrder2 = tradeRepository.queryMarketPayOrderEntityByOutTradeNoForRefund(user2, outTradeNo2);
        assertEquals(TradeOrderStatusEnumVO.CLOSE, closedOrder2.getTradeOrderStatusEnumVO());

        // 3. 幂等校验：user2 重复发起退单 -> 返回 REPEAT，主单 lockCount 保持为 1 不再扣减
        TradeRefundBehaviorEntity repeatRes = tradeRefundOrderService.refundOrder(TradeRefundCommandEntity.builder()
            .userId(user2).outTradeNo(outTradeNo2).source("s01").channel("c01").build());
        log.info("重复退单幂等结果: {}", JSON.toJSONString(repeatRes));
        assertEquals(TradeRefundBehaviorEntity.TradeRefundBehaviorEnum.REPEAT, repeatRes.getTradeRefundBehaviorEnum());
        assertEquals(Integer.valueOf(1), tradeRepository.queryGroupBuyTeamByTeamId(teamId).getLockCount());

        // 4. 场景二（已支付、未成团）：user1 先结算支付 -> team: status=0, lock=1, complete=1 -> 再退单 -> lock=0, complete=0
        tradeSettlementOrderService.settlementMarketPayOrder(TradePaySuccessEntity.builder()
            .source("s01").channel("c01").userId(user1).outTradeNo(outTradeNo1).outTradeTime(new Date()).build());

        TradeRefundBehaviorEntity paidRes = tradeRefundOrderService.refundOrder(TradeRefundCommandEntity.builder()
            .userId(user1).outTradeNo(outTradeNo1).source("s01").channel("c01").build());
        log.info("已支付未成团退单结果: {}", JSON.toJSONString(paidRes));
        assertEquals(TradeRefundBehaviorEntity.TradeRefundBehaviorEnum.SUCCESS, paidRes.getTradeRefundBehaviorEnum());

        GroupBuyTeamEntity teamAfterPaid = tradeRepository.queryGroupBuyTeamByTeamId(teamId);
        assertEquals(Integer.valueOf(0), teamAfterPaid.getLockCount());
        assertEquals(Integer.valueOf(0), teamAfterPaid.getCompleteCount());
        assertEquals(GroupBuyOrderEnumVO.PROGRESS, teamAfterPaid.getStatus());

        // 等待异步 MQ 发送线程执行完成，避免单测提前结束截断日志
        Thread.sleep(500);
    }

    /**
     * 集成测试二：已支付、已成团退单全链路（3人满团 -> 第1/2人退单置 COMPLETE_FAIL(3) -> 第3人最后退单置 FAIL(2)）
     */
    @Test
    public void test_formed_team_refund_complete_fail_to_fail() throws Exception {
        String suffix = RandomStringUtils.randomNumeric(5);
        String[] users = {"rft_u1_" + suffix, "rft_u2_" + suffix, "rft_u3_" + suffix};
        String[] outTradeNos = {
            "RFT" + RandomStringUtils.randomNumeric(9),
            "RFT" + RandomStringUtils.randomNumeric(9),
            "RFT" + RandomStringUtils.randomNumeric(9)
        };

        // 1. 3 人依次锁单并支付结算成团（team: status=COMPLETE(1), lock=3, complete=3）
        String teamId = null;
        for (int i = 0; i < 3; i++) {
            MarketPayOrderEntity locked = lockOrder(users[i], teamId, outTradeNos[i], 3);
            if (null == teamId) {
                teamId = locked.getTeamId();
            }
            tradeSettlementOrderService.settlementMarketPayOrder(TradePaySuccessEntity.builder()
                .source("s01").channel("c01").userId(users[i]).outTradeNo(outTradeNos[i])
                .outTradeTime(new Date()).build());
        }
        GroupBuyTeamEntity formedTeam = tradeRepository.queryGroupBuyTeamByTeamId(teamId);
        assertEquals(GroupBuyOrderEnumVO.COMPLETE, formedTeam.getStatus());
        assertEquals(Integer.valueOf(3), formedTeam.getCompleteCount());

        // 2. 第 1 人退单 -> 主单流转为 COMPLETE_FAIL(3)，lock=2, complete=2
        TradeRefundBehaviorEntity res1 = tradeRefundOrderService.refundOrder(TradeRefundCommandEntity.builder()
            .userId(users[0]).outTradeNo(outTradeNos[0]).source("s01").channel("c01").build());
        assertEquals(TradeRefundBehaviorEntity.TradeRefundBehaviorEnum.SUCCESS, res1.getTradeRefundBehaviorEnum());
        GroupBuyTeamEntity teamAfter1 = tradeRepository.queryGroupBuyTeamByTeamId(teamId);
        assertEquals(GroupBuyOrderEnumVO.COMPLETE_FAIL, teamAfter1.getStatus());
        assertEquals(Integer.valueOf(2), teamAfter1.getCompleteCount());
        assertEquals(Integer.valueOf(2), teamAfter1.getLockCount());

        // 3. 第 2 人退单 -> 主单保持 COMPLETE_FAIL(3)，lock=1, complete=1
        TradeRefundBehaviorEntity res2 = tradeRefundOrderService.refundOrder(TradeRefundCommandEntity.builder()
            .userId(users[1]).outTradeNo(outTradeNos[1]).source("s01").channel("c01").build());
        assertEquals(TradeRefundBehaviorEntity.TradeRefundBehaviorEnum.SUCCESS, res2.getTradeRefundBehaviorEnum());
        GroupBuyTeamEntity teamAfter2 = tradeRepository.queryGroupBuyTeamByTeamId(teamId);
        assertEquals(GroupBuyOrderEnumVO.COMPLETE_FAIL, teamAfter2.getStatus());
        assertEquals(Integer.valueOf(1), teamAfter2.getCompleteCount());
        assertEquals(Integer.valueOf(1), teamAfter2.getLockCount());

        // 4. 第 3 人（最后一笔有效单）退单 -> 主单流转为 FAIL(2)，lock=0, complete=0
        TradeRefundBehaviorEntity res3 = tradeRefundOrderService.refundOrder(TradeRefundCommandEntity.builder()
            .userId(users[2]).outTradeNo(outTradeNos[2]).source("s01").channel("c01").build());
        assertEquals(TradeRefundBehaviorEntity.TradeRefundBehaviorEnum.SUCCESS, res3.getTradeRefundBehaviorEnum());
        GroupBuyTeamEntity teamAfter3 = tradeRepository.queryGroupBuyTeamByTeamId(teamId);
        assertEquals(GroupBuyOrderEnumVO.FAIL, teamAfter3.getStatus());
        assertEquals(Integer.valueOf(0), teamAfter3.getCompleteCount());
        assertEquals(Integer.valueOf(0), teamAfter3.getLockCount());

        // 5. 第 3 人重复退单 -> 幂等返回 REPEAT
        TradeRefundBehaviorEntity res3Repeat = tradeRefundOrderService.refundOrder(TradeRefundCommandEntity.builder()
            .userId(users[2]).outTradeNo(outTradeNos[2]).source("s01").channel("c01").build());
        assertEquals(TradeRefundBehaviorEntity.TradeRefundBehaviorEnum.REPEAT, res3Repeat.getTradeRefundBehaviorEnum());

        Thread.sleep(500);
    }

    private MarketPayOrderEntity lockOrder(String userId, String teamId, String outTradeNo, int targetCount)
        throws Exception {
        Date now = new Date();
        Date endTime = new Date(now.getTime() + 86_400_000L);
        MarketPayOrderEntity entity = tradeLockOrderService.lockMarketPayOrder(
            UserEntity.builder().userId(userId).build(),
            PayActivityEntity.builder()
                .teamId(teamId)
                .activityId(100123L)
                .activityName("测试活动")
                .startTime(now)
                .endTime(endTime)
                .targetCount(targetCount)
                .validTime(15)
                .build(),
            PayDiscountEntity.builder()
                .source("s01")
                .channel("c01")
                .goodsId("9890001")
                .goodsName("手写MyBatis：渐进式源码实践")
                .originalPrice(new BigDecimal("100.00"))
                .deductionPrice(new BigDecimal("80.00"))
                .outTradeNo(outTradeNo)
                .build());
        assertNotNull(entity);
        return entity;
    }

}
