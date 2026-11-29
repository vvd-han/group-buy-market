package com.vvd.test.domain.trade;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import com.alibaba.fastjson.JSON;
import com.vvd.api.IMarketTradeService;
import com.vvd.api.dto.SettlementMarketPayOrderRequestDTO;
import com.vvd.api.dto.SettlementMarketPayOrderResponseDTO;
import com.vvd.api.response.Response;
import com.vvd.domain.trade.model.entity.MarketPayOrderEntity;
import com.vvd.domain.trade.model.entity.PayActivityEntity;
import com.vvd.domain.trade.model.entity.PayDiscountEntity;
import com.vvd.domain.trade.model.entity.UserEntity;
import com.vvd.domain.trade.model.valobj.GroupBuyProgressVO;
import com.vvd.domain.trade.service.ITradeLockOrderService;
import com.vvd.types.enums.ResponseCode;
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
 * @description 拼团交易结算集成测试（验证3人锁单开团 -> 依次结算成团 -> 重复结算/黑名单拦截）
 * @create 2026/11/29 21:40
 */
@Slf4j
@RunWith(SpringRunner.class)
@SpringBootTest
public class TradeSettlementOrderServiceTest {

    @Resource
    private ITradeLockOrderService tradeLockOrderService;

    @Resource
    private IMarketTradeService marketTradeService;

    /**
     * 完整正向联调：3个新用户依次锁单组成一个3人团 -> 依次支付结算 -> 第3人触发成团与本地消息表落库 -> 验证幂等拦截与黑名单拦截
     */
    @Test
    public void test_full_lock_and_settlement_to_complete() throws Exception {
        String batchSuffix = RandomStringUtils.randomNumeric(4);
        String[] userIds = {"settle_u1_" + batchSuffix, "settle_u2_" + batchSuffix, "settle_u3_" + batchSuffix};
        String[] outTradeNos = {
            RandomStringUtils.randomNumeric(12),
            RandomStringUtils.randomNumeric(12),
            RandomStringUtils.randomNumeric(12)
        };

        Date now = new Date();
        Date endTime = new Date(now.getTime() + 86_400_000L);
        String teamId = null;

        // 1. 3个用户依次锁单：第1人开团生成 teamId，第2/3人加入同一个团
        for (int i = 0; i < 3; i++) {
            MarketPayOrderEntity lockOrder = tradeLockOrderService.lockMarketPayOrder(
                UserEntity.builder().userId(userIds[i]).build(),
                PayActivityEntity.builder()
                    .teamId(teamId)
                    .activityId(100123L)
                    .activityName("测试活动")
                    .startTime(now)
                    .endTime(endTime)
                    .targetCount(3)
                    .validTime(15)
                    .build(),
                PayDiscountEntity.builder()
                    .source("s01")
                    .channel("c01")
                    .goodsId("9890001")
                    .goodsName("手写MyBatis：渐进式源码实践")
                    .originalPrice(new BigDecimal("100.00"))
                    .deductionPrice(new BigDecimal("80.00"))
                    .outTradeNo(outTradeNos[i])
                    .build());
            assertNotNull(lockOrder);
            assertNotNull(lockOrder.getTeamId());
            if (null == teamId) {
                teamId = lockOrder.getTeamId();
            }
            log.info("第 {} 人锁单成功 teamId:{} orderId:{}", i + 1, teamId, lockOrder.getOrderId());
        }

        // 2. 3个用户依次触发支付结算接口，第3人支付完成后应满员成团并写入 notify_task
        for (int i = 0; i < 3; i++) {
            SettlementMarketPayOrderRequestDTO req = new SettlementMarketPayOrderRequestDTO();
            req.setSource("s01");
            req.setChannel("c01");
            req.setUserId(userIds[i]);
            req.setOutTradeNo(outTradeNos[i]);
            req.setOutTradeTime(new Date());

            Response<SettlementMarketPayOrderResponseDTO> res = marketTradeService.settlementMarketPayOrder(req);
            log.info("第 {} 人结算结果: {}", i + 1, JSON.toJSONString(res));
            assertEquals(ResponseCode.SUCCESS.getCode(), res.getCode());
            assertEquals(teamId, res.getData().getTeamId());
        }

        // 3. 校验最终拼团进度：完成人数已等于目标人数 3
        GroupBuyProgressVO progress = tradeLockOrderService.queryGroupBuyProgress(teamId);
        assertNotNull(progress);
        assertEquals(Integer.valueOf(3), progress.getCompleteCount());
        assertEquals(Integer.valueOf(3), progress.getTargetCount());

        // 4. 重复结算幂等验证：再次对已完成的第3单发起结算应拦截 E0104
        SettlementMarketPayOrderRequestDTO dupReq = new SettlementMarketPayOrderRequestDTO();
        dupReq.setSource("s01");
        dupReq.setChannel("c01");
        dupReq.setUserId(userIds[2]);
        dupReq.setOutTradeNo(outTradeNos[2]);
        dupReq.setOutTradeTime(new Date());
        Response<SettlementMarketPayOrderResponseDTO> dupRes = marketTradeService.settlementMarketPayOrder(dupReq);
        log.info("重复结算拦截结果: {}", JSON.toJSONString(dupRes));
        assertEquals(ResponseCode.E0104.getCode(), dupRes.getCode());

        // 5. 黑名单渠道拦截验证：使用 s02/c02 发起结算应直接拦截 E0105
        SettlementMarketPayOrderRequestDTO blackReq = new SettlementMarketPayOrderRequestDTO();
        blackReq.setSource("s02");
        blackReq.setChannel("c02");
        blackReq.setUserId(userIds[0]);
        blackReq.setOutTradeNo(outTradeNos[0]);
        blackReq.setOutTradeTime(new Date());
        Response<SettlementMarketPayOrderResponseDTO> blackRes = marketTradeService.settlementMarketPayOrder(blackReq);
        log.info("渠道黑名单拦截结果: {}", JSON.toJSONString(blackRes));
        assertEquals(ResponseCode.E0105.getCode(), blackRes.getCode());
    }

}
