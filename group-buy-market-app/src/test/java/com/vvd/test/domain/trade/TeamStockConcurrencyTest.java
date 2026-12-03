package com.vvd.test.domain.trade;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.vvd.api.IMarketTradeService;
import com.vvd.api.dto.RefundMarketPayOrderRequestDTO;
import com.vvd.api.dto.RefundMarketPayOrderResponseDTO;
import com.vvd.api.response.Response;
import com.vvd.domain.trade.model.entity.MarketPayOrderEntity;
import com.vvd.domain.trade.model.entity.PayActivityEntity;
import com.vvd.domain.trade.model.entity.PayDiscountEntity;
import com.vvd.domain.trade.model.entity.UserEntity;
import com.vvd.domain.trade.model.valobj.GroupBuyProgressVO;
import com.vvd.domain.trade.service.ITradeLockOrderService;
import com.vvd.domain.trade.service.lock.factory.TradeLockRuleFilterFactory;
import com.vvd.infrastructure.redis.IRedisService;
import com.vvd.trigger.job.GroupBuyNotifyJob;
import com.vvd.types.enums.ResponseCode;
import com.vvd.types.exception.AppException;
import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javax.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.RandomStringUtils;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.junit4.SpringRunner;

/**
 * @author hanjiazhi
 * @description V2.5 高并发无锁原子占坑防超卖 + 退单恢复再参团 + 回调任务分布式锁集成测试
 * @create 2026/12/03 21:03
 */
@Slf4j
@RunWith(SpringRunner.class)
@SpringBootTest
public class TeamStockConcurrencyTest {

    @Resource
    private ITradeLockOrderService tradeLockOrderService;

    @Resource
    private IMarketTradeService marketTradeService;

    @Resource
    private IRedisService redisService;

    @Resource
    private GroupBuyNotifyJob groupBuyNotifyJob;

    @Resource
    private RedissonClient redissonClient;

    /**
     * 测试一：10 线程并发抢 3 人团剩余 2 个名额 -> 恰好 2 成功、8 个被 E0107 拦截、0 超卖、Redis 计数精确为 2；
     *        随后 1 名未支付成员退单 -> MQ 恢复额度 -> 第 4 位新用户成功补位参团（Day 6 + Day 7 全闭环）
     */
    @Test
    public void test_concurrent_occupy_and_refund_rejoin_loop() throws Exception {
        Long activityId = 100123L;
        String suffix = RandomStringUtils.randomNumeric(5);
        Date now = new Date();
        Date futureEnd = new Date(now.getTime() + 86_400_000L);

        // 1. 团长首次开团（占用第 1 个名额，不走 Redis teamStockKey）
        String leaderUserId = "d7_leader_" + suffix;
        String leaderOutTradeNo = "D7L" + RandomStringUtils.randomNumeric(9);
        MarketPayOrderEntity leaderOrder = lockOrder(leaderUserId, null, leaderOutTradeNo, now, futureEnd);
        String teamId = leaderOrder.getTeamId();
        assertNotNull(teamId);

        // 2. 10 个不同用户同时发枪争抢剩余 2 个名额
        int threadCount = 10;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch readyLatch = new CountDownLatch(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger stockFullRejectCount = new AtomicInteger(0);
        List<String[]> winners = new CopyOnWriteArrayList<>();

        for (int i = 0; i < threadCount; i++) {
            final int idx = i;
            executor.submit(() -> {
                String uid = "d7_u" + idx + "_" + suffix;
                String outTradeNo = "D7J" + idx + RandomStringUtils.randomNumeric(8);
                readyLatch.countDown();
                try {
                    startLatch.await();
                    lockOrder(uid, teamId, outTradeNo, now, futureEnd);
                    successCount.incrementAndGet();
                    winners.add(new String[]{uid, outTradeNo});
                } catch (AppException e) {
                    if (ResponseCode.E0107.getCode().equals(e.getCode())) {
                        stockFullRejectCount.incrementAndGet();
                    } else {
                        log.error("非预期业务异常 uid:{} code:{}", uid, e.getCode(), e);
                    }
                } catch (Exception e) {
                    log.error("并发参团异常 uid:{}", uid, e);
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        assertTrue("并发线程就绪超时", readyLatch.await(10, TimeUnit.SECONDS));
        startLatch.countDown();
        assertTrue("并发参团执行超时", doneLatch.await(20, TimeUnit.SECONDS));
        executor.shutdown();

        // 3. 断言 0 超卖：恰好 2 人抢到、8 人被 E0107 拦在 Redis 层
        log.info("10线程抢2坑结果 teamId:{} 成功:{} E0107拦截:{}", teamId, successCount.get(), stockFullRejectCount.get());
        assertEquals(2, successCount.get());
        assertEquals(8, stockFullRejectCount.get());

        // 断言 MySQL 锁单总数 = 3（团长1 + 参团2）
        GroupBuyProgressVO progress = tradeLockOrderService.queryGroupBuyProgress(teamId);
        assertEquals(Integer.valueOf(3), progress.getLockCount());

        // 断言 Redis 占坑计数精确等于 2（证明 8 个被拒请求已正确 decr 回退，无计数虚高泄漏）
        String stockKey = TradeLockRuleFilterFactory.generateTeamStockKey(activityId, teamId);
        assertEquals(Long.valueOf(2L), redisService.getAtomicLong(stockKey));

        // 4. 让其中 1 名未支付的参团成功用户发起退单
        String[] refundTarget = winners.get(0);
        Response<RefundMarketPayOrderResponseDTO> refundRes = marketTradeService.refundMarketPayOrder(
            RefundMarketPayOrderRequestDTO.builder()
                .userId(refundTarget[0])
                .outTradeNo(refundTarget[1])
                .source("s01")
                .channel("c01")
                .build());
        assertEquals(ResponseCode.SUCCESS.getCode(), refundRes.getCode());
        assertEquals("success", refundRes.getData().getCode());

        // 5. 等待 RabbitMQ 消费完成后 Redis 恢复量变为 1
        String recoveryKey = TradeLockRuleFilterFactory.generateRecoveryTeamStockKey(activityId, teamId);
        Long recovered = waitForAtomicLong(recoveryKey, 1L, 5000L);
        assertEquals(Long.valueOf(1L), recovered);

        // 6. 新用户再次参团 -> 借由恢复额度成功占坑并落库，DB lock_count 回到 3
        String newcomer = "d7_rejoin_" + suffix;
        String newcomerTradeNo = "D7R" + RandomStringUtils.randomNumeric(9);
        MarketPayOrderEntity rejoinOrder = lockOrder(newcomer, teamId, newcomerTradeNo, now, futureEnd);
        assertNotNull(rejoinOrder);
        assertEquals(teamId, rejoinOrder.getTeamId());

        GroupBuyProgressVO progressAfterRejoin = tradeLockOrderService.queryGroupBuyProgress(teamId);
        assertEquals(Integer.valueOf(3), progressAfterRejoin.getLockCount());
        log.info("退单恢复后新用户成功补位参团 teamId:{} newcomer:{} lockCount:{}",
            teamId, newcomer, progressAfterRejoin.getLockCount());
    }

    /**
     * 测试二：GroupBuyNotifyJob 带 Redisson 分布式锁执行正常，且执行完毕后锁自动释放
     */
    @Test
    public void test_notify_job_distributed_lock() {
        groupBuyNotifyJob.exec();
        RLock lock = redissonClient.getLock("group_buy_market_notify_job_exec");
        assertFalse("GroupBuyNotifyJob 执行完毕后分布式锁应已释放", lock.isLocked());
    }

    private MarketPayOrderEntity lockOrder(String userId, String teamId, String outTradeNo, Date start, Date end)
        throws Exception {
        return tradeLockOrderService.lockMarketPayOrder(
            UserEntity.builder().userId(userId).build(),
            PayActivityEntity.builder()
                .teamId(teamId)
                .activityId(100123L)
                .activityName("测试活动")
                .startTime(start)
                .endTime(end)
                .targetCount(3)
                .validTime(15)
                .build(),
            PayDiscountEntity.builder()
                .source("s01")
                .channel("c01")
                .goodsId("9890001")
                .goodsName("测试商品")
                .originalPrice(new BigDecimal("100.00"))
                .deductionPrice(new BigDecimal("80.00"))
                .outTradeNo(outTradeNo)
                .build());
    }

    private Long waitForAtomicLong(String key, long expected, long timeoutMs) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        Long val = 0L;
        while (System.currentTimeMillis() < deadline) {
            val = redisService.getAtomicLong(key);
            if (val != null && val >= expected) {
                return val;
            }
            Thread.sleep(100L);
        }
        return val;
    }

}
