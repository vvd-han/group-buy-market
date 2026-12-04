package com.vvd.test.infrastructure;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.vvd.api.IMarketIndexService;
import com.vvd.api.dto.GoodsMarketRequestDTO;
import com.vvd.api.dto.GoodsMarketResponseDTO;
import com.vvd.api.response.Response;
import com.vvd.domain.activity.adapter.repository.IActivityRepository;
import com.vvd.domain.activity.model.valobj.GroupBuyActivityDiscountVO;
import com.vvd.infrastructure.adapter.repository.AbstractRepository;
import com.vvd.infrastructure.dao.po.GroupBuyActivity;
import com.vvd.infrastructure.dao.po.GroupBuyDiscount;
import com.vvd.infrastructure.dcc.DCCService;
import com.vvd.infrastructure.redis.IRedisService;
import com.vvd.types.enums.ResponseCode;
import java.util.concurrent.atomic.AtomicInteger;
import javax.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.RandomStringUtils;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.redisson.api.RTopic;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author hanjiazhi
 * @description Day 8 函数式缓存降级（AbstractRepository + DCC）与自定义注解动态限流（RateLimiterAOP）验收测试
 * @create 2026/12/04 11:55
 */
@Slf4j
@RunWith(SpringRunner.class)
@SpringBootTest
public class CacheAndRateLimiterTest {

    @Resource
    private IActivityRepository activityRepository;

    @Resource
    private IRedisService redisService;

    @Resource
    private DCCService dccService;

    @Resource(name = "dccTopic")
    private RTopic dccTopic;

    @Resource
    private IMarketIndexService marketIndexService;

    /**
     * 单元测试：验证 AbstractRepository.getFromCacheOrDb 的命中、回源写入、空值不缓存、TTL 重载与降级直查 DB
     */
    @Test
    public void test_abstract_repository_cache_and_fallback_unit() {
        IRedisService mockRedis = mock(IRedisService.class);
        DCCService mockDcc = mock(DCCService.class);

        TestRepository repo = new TestRepository();
        ReflectionTestUtils.setField(repo, "redisService", mockRedis);
        ReflectionTestUtils.setField(repo, "dccService", mockDcc);

        // 1. 缓存开启 + 未命中 -> 回源 DB 并写回 Redis
        when(mockDcc.isCacheOpenSwitch()).thenReturn(true);
        when(mockRedis.getValue("k1")).thenReturn(null);
        AtomicInteger dbHits = new AtomicInteger(0);
        String v1 = repo.load("k1", () -> {
            dbHits.incrementAndGet();
            return "db_val_1";
        });
        assertEquals("db_val_1", v1);
        assertEquals(1, dbHits.get());
        verify(mockRedis, times(1)).setValue("k1", "db_val_1");

        // 2. 缓存开启 + 命中 -> 直接返回缓存，0 次 DB 回源
        when(mockRedis.getValue("k1")).thenReturn("cached_val_1");
        String v1Cached = repo.load("k1", () -> {
            dbHits.incrementAndGet();
            return "should_not_hit_db";
        });
        assertEquals("cached_val_1", v1Cached);
        assertEquals(1, dbHits.get());

        // 3. 缓存开启 + DB 返回 null -> 返回 null 且不写 Redis
        when(mockRedis.getValue("k_null")).thenReturn(null);
        assertNull(repo.load("k_null", () -> null));
        verify(mockRedis, never()).setValue("k_null", null);

        // 4. 带过期时间重载正确透传 expired
        when(mockRedis.getValue("k_ttl")).thenReturn(null);
        assertEquals("ttl_val", repo.loadWithTtl("k_ttl", () -> "ttl_val", 5000L));
        verify(mockRedis, times(1)).setValue("k_ttl", "ttl_val", 5000L);

        // 5. 缓存关闭（降级）-> 直接查 DB，不访问 Redis
        when(mockDcc.isCacheOpenSwitch()).thenReturn(false);
        String vFallback = repo.load("k_down", () -> {
            dbHits.incrementAndGet();
            return "direct_db";
        });
        assertEquals("direct_db", vFallback);
        assertEquals(2, dbHits.get());
        verify(mockRedis, never()).getValue("k_down");
        verify(mockRedis, never()).setValue("k_down", "direct_db");
    }

    /**
     * 集成测试：验证 ActivityRepository 真实 Redis 写入/反序列化及 DCC cacheOpenSwitch 热切换降级
     */
    @Test
    public void test_activity_repository_redis_cache_and_dcc_switch() throws Exception {
        Long activityId = 100123L;
        String activityKey = GroupBuyActivity.cacheRedisKey(activityId);
        redisService.remove(activityKey);

        try {
            // 确保缓存开关开启
            publishAndWait("cacheOpenSwitch,0", () -> dccService.isCacheOpenSwitch());

            // 首次查询：回源 DB 并写入 Redis（同时写入对应折扣缓存）
            GroupBuyActivityDiscountVO first = activityRepository.queryGroupBuyActivityDiscountVO(activityId);
            assertNotNull(first);
            assertNotNull(first.getGroupBuyDiscount());

            GroupBuyActivity cachedActivity = redisService.getValue(activityKey);
            assertNotNull("活动 PO 应已写入 Redis 缓存", cachedActivity);
            assertEquals(activityId, cachedActivity.getActivityId());

            String discountKey = GroupBuyDiscount.cacheRedisKey(cachedActivity.getDiscountId());
            GroupBuyDiscount cachedDiscount = redisService.getValue(discountKey);
            assertNotNull("折扣 PO 应已写入 Redis 缓存", cachedDiscount);

            // 二次查询：直接命中 Redis 并正确反序列化
            GroupBuyActivityDiscountVO second = activityRepository.queryGroupBuyActivityDiscountVO(activityId);
            assertNotNull(second);
            assertEquals(first.getActivityName(), second.getActivityName());
            assertEquals(first.getGroupBuyDiscount().getMarketExpr(), second.getGroupBuyDiscount().getMarketExpr());

            // 动态推送 DCC 关闭缓存开关 -> 降级直查 DB，不应重新写回 Redis
            publishAndWait("cacheOpenSwitch,1", () -> !dccService.isCacheOpenSwitch());
            redisService.remove(activityKey);
            GroupBuyActivityDiscountVO fallback = activityRepository.queryGroupBuyActivityDiscountVO(activityId);
            assertNotNull(fallback);
            assertFalse("缓存降级关闭时不应写入 Redis", redisService.isExists(activityKey));
        } finally {
            publishAndWait("cacheOpenSwitch,0", () -> dccService.isCacheOpenSwitch());
        }
    }

    /**
     * 集成测试：验证 @RateLimiterAccessInterceptor 令牌桶限流、24h 黑名单、按 userId 维度隔离及 DCC 一键关闭限流
     */
    @Test
    public void test_rate_limiter_aop_blacklist_isolation_and_dcc_switch() throws Exception {
        String userA = "rl_userA_" + RandomStringUtils.randomNumeric(6);
        String userB = "rl_userB_" + RandomStringUtils.randomNumeric(6);

        try {
            publishAndWait("rateLimiterSwitch,open", () -> dccService.isRateLimiterOpen());

            // 1. userA 第 1 次请求 -> 拿到令牌放行（非人群用户返回 E0002，不是 0006）
            Response<GoodsMarketResponseDTO> res1 = marketIndexService.queryGroupBuyMarketConfig(buildReq(userA));
            assertNotEquals(ResponseCode.RATE_LIMITER.getCode(), res1.getCode());

            // 2. userA 立刻发起第 2 次请求（< 1s）-> 触发令牌桶限流返回 0006，并记黑名单 1 次（达阈值 blacklistCount=1）
            Response<GoodsMarketResponseDTO> res2 = marketIndexService.queryGroupBuyMarketConfig(buildReq(userA));
            assertEquals(ResponseCode.RATE_LIMITER.getCode(), res2.getCode());

            // 3. userB 立刻发起请求 -> 按 userId 独立分桶，不受 userA 限流/黑名单影响
            Response<GoodsMarketResponseDTO> resB = marketIndexService.queryGroupBuyMarketConfig(buildReq(userB));
            assertNotEquals(ResponseCode.RATE_LIMITER.getCode(), resB.getCode());

            // 4. 等待 1.1s 令牌恢复后，userA 再次请求 -> 已被拉黑，仍返回 0006
            Thread.sleep(1100L);
            Response<GoodsMarketResponseDTO> res3 = marketIndexService.queryGroupBuyMarketConfig(buildReq(userA));
            assertEquals(ResponseCode.RATE_LIMITER.getCode(), res3.getCode());

            // 5. DCC 动态关闭限流总开关 -> 被拉黑的 userA 立即恢复放行
            publishAndWait("rateLimiterSwitch,close", () -> !dccService.isRateLimiterOpen());
            Response<GoodsMarketResponseDTO> res4 = marketIndexService.queryGroupBuyMarketConfig(buildReq(userA));
            assertNotEquals(ResponseCode.RATE_LIMITER.getCode(), res4.getCode());
            log.info("DCC 关闭限流后 userA 放行响应 code:{}", res4.getCode());
        } finally {
            publishAndWait("rateLimiterSwitch,open", () -> dccService.isRateLimiterOpen());
        }
    }

    private GoodsMarketRequestDTO buildReq(String userId) {
        GoodsMarketRequestDTO req = new GoodsMarketRequestDTO();
        req.setUserId(userId);
        req.setSource("s01");
        req.setChannel("c01");
        req.setGoodsId("9890001");
        return req;
    }

    private void publishAndWait(String message, java.util.function.BooleanSupplier condition) throws Exception {
        dccTopic.publish(message);
        long deadline = System.currentTimeMillis() + 3000L;
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(50L);
        }
        assertTrue("DCC 动态配置未在预期时间内生效: " + message, condition.getAsBoolean());
    }

    private static class TestRepository extends AbstractRepository {

        <T> T load(String key, java.util.function.Supplier<T> supplier) {
            return getFromCacheOrDb(key, supplier);
        }

        <T> T loadWithTtl(String key, java.util.function.Supplier<T> supplier, long expired) {
            return getFromCacheOrDb(key, supplier, expired);
        }

    }

}
