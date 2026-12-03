package com.vvd.test.trigger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import com.alibaba.fastjson.JSON;
import com.vvd.api.IMarketTradeService;
import com.vvd.api.dto.RefundMarketPayOrderRequestDTO;
import com.vvd.api.dto.RefundMarketPayOrderResponseDTO;
import com.vvd.api.response.Response;
import com.vvd.domain.trade.adapter.repository.ITradeRepository;
import com.vvd.domain.trade.model.entity.GroupBuyTeamEntity;
import com.vvd.domain.trade.model.entity.MarketPayOrderEntity;
import com.vvd.domain.trade.model.entity.PayActivityEntity;
import com.vvd.domain.trade.model.entity.PayDiscountEntity;
import com.vvd.domain.trade.model.entity.UserEntity;
import com.vvd.domain.trade.model.valobj.RefundTypeEnumVO;
import com.vvd.domain.trade.model.valobj.TeamRefundSuccess;
import com.vvd.domain.trade.model.valobj.TradeOrderStatusEnumVO;
import com.vvd.domain.trade.service.ITradeLockOrderService;
import com.vvd.domain.trade.service.ITradeRefundOrderService;
import com.vvd.domain.trade.service.lock.factory.TradeLockRuleFilterFactory;
import com.vvd.infrastructure.redis.IRedisService;
import com.vvd.trigger.job.TimeoutRefundJob;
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
 * @description V2.0 逆向退单闭环集成测试（HTTP退单接口 + RabbitMQ消费恢复Redis锁单计数 + 重复消费防重 + 超时未支付自动退单Job）
 * @create 2026/12/03 15:08
 */
@Slf4j
@RunWith(SpringRunner.class)
@SpringBootTest
public class TradeRefundV2IntegrationTest {

    @Resource
    private IMarketTradeService marketTradeService;

    @Resource
    private ITradeLockOrderService tradeLockOrderService;

    @Resource
    private ITradeRefundOrderService tradeRefundOrderService;

    @Resource
    private ITradeRepository tradeRepository;

    @Resource
    private IRedisService redisService;

    @Resource
    private TimeoutRefundJob timeoutRefundJob;

    /**
     * 测试一：HTTP 退单参数校验 + 正常退单 + 重复退单幂等 + RabbitMQ 真实消费恢复 Redis 锁单量 + 重复消费防重
     */
    @Test
    public void test_http_refund_and_mq_recovery_idempotency() throws Exception {
        // 1. 非法参数拦截校验
        Response<RefundMarketPayOrderResponseDTO> illegalRes = marketTradeService.refundMarketPayOrder(
            RefundMarketPayOrderRequestDTO.builder().userId("").outTradeNo("").source("s01").channel("c01").build());
        assertEquals(ResponseCode.ILLEGAL_PARAMETER.getCode(), illegalRes.getCode());

        // 2. 两个用户锁单进入同一拼团
        String suffix = RandomStringUtils.randomNumeric(5);
        String user1 = "v2_u1_" + suffix;
        String user2 = "v2_u2_" + suffix;
        String outTradeNo1 = "V2A" + RandomStringUtils.randomNumeric(9);
        String outTradeNo2 = "V2B" + RandomStringUtils.randomNumeric(9);

        Date now = new Date();
        Date futureEnd = new Date(now.getTime() + 86_400_000L);
        MarketPayOrderEntity order1 = lockOrder(user1, null, outTradeNo1, now, futureEnd);
        String teamId = order1.getTeamId();
        MarketPayOrderEntity order2 = lockOrder(user2, teamId, outTradeNo2, now, futureEnd);

        // 3. 调用 HTTP 退单接口退掉 user2（未支付、未成团）
        RefundMarketPayOrderRequestDTO refundReq = RefundMarketPayOrderRequestDTO.builder()
            .userId(user2).outTradeNo(outTradeNo2).source("s01").channel("c01").build();
        Response<RefundMarketPayOrderResponseDTO> firstRes = marketTradeService.refundMarketPayOrder(refundReq);
        log.info("V2.0 HTTP 首次退单响应: {}", JSON.toJSONString(firstRes));
        assertEquals(ResponseCode.SUCCESS.getCode(), firstRes.getCode());
        assertNotNull(firstRes.getData());
        assertEquals("success", firstRes.getData().getCode());
        assertEquals(order2.getOrderId(), firstRes.getData().getOrderId());

        // 4. 重复调用 HTTP 退单接口 -> 返回幂等 repeat
        Response<RefundMarketPayOrderResponseDTO> repeatRes = marketTradeService.refundMarketPayOrder(refundReq);
        log.info("V2.0 HTTP 重复退单响应: {}", JSON.toJSONString(repeatRes));
        assertEquals(ResponseCode.SUCCESS.getCode(), repeatRes.getCode());
        assertEquals("repeat", repeatRes.getData().getCode());

        // 5. 轮询等待 RefundSuccessTopicListener 消费 RabbitMQ 消息并恢复 Redis 锁单量
        String recoveryKey = TradeLockRuleFilterFactory.generateRecoveryTeamStockKey(100123L, teamId);
        Long recovered = waitForRecoveryCount(recoveryKey, 1L, 5000L);
        log.info("MQ 消费完成，Redis 恢复计数 key:{} value:{}", recoveryKey, recovered);
        assertEquals(Long.valueOf(1L), recovered);

        // 6. 模拟 MQ 重复投递同一笔退单消息 -> 受 refund_lock_{orderId} 保护，恢复计数保持为 1 不重复累加
        TeamRefundSuccess duplicateMsg = TeamRefundSuccess.builder()
            .type(RefundTypeEnumVO.UNPAID_UNLOCK.getCode())
            .userId(user2)
            .teamId(teamId)
            .activityId(100123L)
            .orderId(order2.getOrderId())
            .outTradeNo(outTradeNo2)
            .build();
        tradeRefundOrderService.restoreTeamLockStock(duplicateMsg);
        assertEquals(Long.valueOf(1L), redisService.getAtomicLong(recoveryKey));

        // 7. 验证已成团退单消息（PAID_FORMED）不会增加 Redis 恢复计数
        TeamRefundSuccess formedMsg = TeamRefundSuccess.builder()
            .type(RefundTypeEnumVO.PAID_FORMED.getCode())
            .userId(user1)
            .teamId(teamId)
            .activityId(100123L)
            .orderId(order1.getOrderId())
            .outTradeNo(outTradeNo1)
            .build();
        tradeRefundOrderService.restoreTeamLockStock(formedMsg);
        assertEquals(Long.valueOf(1L), redisService.getAtomicLong(recoveryKey));
    }

    /**
     * 测试二：TimeoutRefundJob 自动扫描超时未支付拼单并完成退单与锁单量释放
     */
    @Test
    public void test_timeout_refund_job_auto_refund() throws Exception {
        String suffix = RandomStringUtils.randomNumeric(5);
        String user = "v2_to_" + suffix;
        String outTradeNo = "V2T" + RandomStringUtils.randomNumeric(9);

        // 构造一笔已超时的未支付锁单（endTime 设为 2 分钟前，确保被超时扫描 SQL 捕获）
        Date startTime = new Date(System.currentTimeMillis() - 600_000L);
        Date expiredEndTime = new Date(System.currentTimeMillis() - 120_000L);
        MarketPayOrderEntity expiredOrder = lockOrder(user, null, outTradeNo, startTime, expiredEndTime);
        String teamId = expiredOrder.getTeamId();

        // 分批触发定时任务，直到本测试构造的超时单被扫描并退单关闭（兼容库里已有历史超时测试数据）
        MarketPayOrderEntity current = null;
        for (int i = 0; i < 10; i++) {
            timeoutRefundJob.exec();
            current = tradeRepository.queryMarketPayOrderEntityByOutTradeNoForRefund(user, outTradeNo);
            if (null != current && TradeOrderStatusEnumVO.CLOSE.equals(current.getTradeOrderStatusEnumVO())) {
                break;
            }
        }

        assertNotNull(current);
        assertEquals(TradeOrderStatusEnumVO.CLOSE, current.getTradeOrderStatusEnumVO());

        GroupBuyTeamEntity teamAfterJob = tradeRepository.queryGroupBuyTeamByTeamId(teamId);
        assertEquals(Integer.valueOf(0), teamAfterJob.getLockCount());

        // 验证超时退单同样触发 MQ 消费并恢复 Redis 锁单量
        String recoveryKey = TradeLockRuleFilterFactory.generateRecoveryTeamStockKey(100123L, teamId);
        Long recovered = waitForRecoveryCount(recoveryKey, 1L, 5000L);
        assertEquals(Long.valueOf(1L), recovered);
    }

    private Long waitForRecoveryCount(String recoveryKey, long expected, long timeoutMs) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        Long current = null;
        while (System.currentTimeMillis() < deadline) {
            current = redisService.getAtomicLong(recoveryKey);
            if (null != current && current >= expected) {
                return current;
            }
            Thread.sleep(100);
        }
        return current;
    }

    private MarketPayOrderEntity lockOrder(String userId, String teamId, String outTradeNo,
                                           Date startTime, Date endTime) throws Exception {
        MarketPayOrderEntity entity = tradeLockOrderService.lockMarketPayOrder(
            UserEntity.builder().userId(userId).build(),
            PayActivityEntity.builder()
                .teamId(teamId)
                .activityId(100123L)
                .activityName("测试活动")
                .startTime(startTime)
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
                .outTradeNo(outTradeNo)
                .build());
        assertNotNull(entity);
        return entity;
    }

}
