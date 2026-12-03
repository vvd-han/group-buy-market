package com.vvd.test.domain.trade;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.vvd.domain.trade.adapter.repository.ITradeRepository;
import com.vvd.domain.trade.model.aggregate.GroupBuyOrderAggregate;
import com.vvd.domain.trade.model.entity.GroupBuyActivityEntity;
import com.vvd.domain.trade.model.entity.PayActivityEntity;
import com.vvd.domain.trade.model.entity.PayDiscountEntity;
import com.vvd.domain.trade.model.entity.TradeLockRuleCommandEntity;
import com.vvd.domain.trade.model.entity.TradeLockRuleFilterBackEntity;
import com.vvd.domain.trade.model.entity.UserEntity;
import com.vvd.domain.trade.service.lock.TradeLockOrderService;
import com.vvd.domain.trade.service.lock.factory.TradeLockRuleFilterFactory;
import com.vvd.domain.trade.service.lock.filter.ActivityUsabilityRuleFilter;
import com.vvd.domain.trade.service.lock.filter.TeamStockOccupyRuleFilter;
import com.vvd.domain.trade.service.lock.filter.UserTakeLimitRuleFilter;
import com.vvd.types.design.framework.link.model2.chain.BusinessLinkedList;
import com.vvd.types.enums.ActivityStatusEnumVO;
import com.vvd.types.enums.ResponseCode;
import com.vvd.types.exception.AppException;
import java.util.Date;
import org.junit.Before;
import org.junit.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author hanjiazhi
 * @description 拼团锁单规则责任链单元测试（覆盖正常放行及各类拦截场景）
 * @create 2026/11/27 22:23
 */
public class TradeLockRuleFilterTest {

    private ITradeRepository repository;

    private BusinessLinkedList<TradeLockRuleCommandEntity, TradeLockRuleFilterFactory.DynamicContext, TradeLockRuleFilterBackEntity> tradeRuleFilter;

    @Before
    public void setUp() {
        repository = mock(ITradeRepository.class);

        // 构造 3 节点责任链并注入 Mock 仓储，纯内存验证业务规则，不依赖外部数据库和 Redis
        ActivityUsabilityRuleFilter activityFilter = new ActivityUsabilityRuleFilter();
        UserTakeLimitRuleFilter userLimitFilter = new UserTakeLimitRuleFilter();
        TeamStockOccupyRuleFilter teamStockFilter = new TeamStockOccupyRuleFilter();
        ReflectionTestUtils.setField(activityFilter, "repository", repository);
        ReflectionTestUtils.setField(userLimitFilter, "repository", repository);
        ReflectionTestUtils.setField(teamStockFilter, "repository", repository);

        TradeLockRuleFilterFactory factory = new TradeLockRuleFilterFactory();
        tradeRuleFilter = factory.tradeRuleFilter(activityFilter, userLimitFilter, teamStockFilter);
    }

    /**
     * 正常场景：活动生效、在有效期内、用户未达限购上限 -> 放行并返回用户历史参与次数
     */
    @Test
    public void test_apply_success() throws Exception {
        Long activityId = 100123L;
        String userId = "vvd_user_01";
        when(repository.queryGroupBuyActivityEntityByActivityId(activityId))
            .thenReturn(buildActivity(activityId, ActivityStatusEnumVO.EFFECTIVE, -60_000L, 60_000L, 2));
        when(repository.queryOrderCountByActivityId(activityId, userId)).thenReturn(1);

        TradeLockRuleFilterBackEntity back = tradeRuleFilter.apply(
            TradeLockRuleCommandEntity.builder().activityId(activityId).userId(userId).build(),
            new TradeLockRuleFilterFactory.DynamicContext());

        assertNotNull(back);
        assertEquals(Integer.valueOf(1), back.getUserTakeOrderCount());
        // 首次开团 teamId 为空，不应调用 Redis 占坑且恢复 Key 为空
        assertNull(back.getRecoveryTeamStockKey());
        verify(repository, never()).occupyTeamStock(anyString(), anyString(), anyInt(), anyInt());
    }

    /**
     * 正常场景：参团（teamId 非空）且 Redis 缓存占坑成功 -> 放行并返回 recoveryTeamStockKey
     */
    @Test
    public void test_apply_join_team_occupy_success() throws Exception {
        Long activityId = 100123L;
        String userId = "vvd_user_02";
        String teamId = "team_88888888";
        String expectedStockKey = TradeLockRuleFilterFactory.generateTeamStockKey(activityId, teamId);
        String expectedRecoveryKey = TradeLockRuleFilterFactory.generateRecoveryTeamStockKey(activityId, teamId);

        when(repository.queryGroupBuyActivityEntityByActivityId(activityId))
            .thenReturn(buildActivity(activityId, ActivityStatusEnumVO.EFFECTIVE, -60_000L, 60_000L, 2));
        when(repository.queryOrderCountByActivityId(activityId, userId)).thenReturn(0);
        when(repository.occupyTeamStock(expectedStockKey, expectedRecoveryKey, 3, 15)).thenReturn(true);

        TradeLockRuleFilterBackEntity back = tradeRuleFilter.apply(
            TradeLockRuleCommandEntity.builder().activityId(activityId).userId(userId).teamId(teamId).build(),
            new TradeLockRuleFilterFactory.DynamicContext());

        assertNotNull(back);
        assertEquals(Integer.valueOf(0), back.getUserTakeOrderCount());
        assertEquals(expectedRecoveryKey, back.getRecoveryTeamStockKey());
    }

    /**
     * 异常场景：参团时 Redis 缓存名额已满 -> 拦截并抛出 E0107
     */
    @Test
    public void test_apply_join_team_occupy_fail() throws Exception {
        Long activityId = 100123L;
        String userId = "vvd_user_03";
        String teamId = "team_full_001";
        String expectedStockKey = TradeLockRuleFilterFactory.generateTeamStockKey(activityId, teamId);
        String expectedRecoveryKey = TradeLockRuleFilterFactory.generateRecoveryTeamStockKey(activityId, teamId);

        when(repository.queryGroupBuyActivityEntityByActivityId(activityId))
            .thenReturn(buildActivity(activityId, ActivityStatusEnumVO.EFFECTIVE, -60_000L, 60_000L, 2));
        when(repository.queryOrderCountByActivityId(activityId, userId)).thenReturn(0);
        when(repository.occupyTeamStock(expectedStockKey, expectedRecoveryKey, 3, 15)).thenReturn(false);

        try {
            tradeRuleFilter.apply(
                TradeLockRuleCommandEntity.builder().activityId(activityId).userId(userId).teamId(teamId).build(),
                new TradeLockRuleFilterFactory.DynamicContext());
            fail("预期应抛出缓存库存不足异常 E0107");
        } catch (AppException e) {
            assertEquals(ResponseCode.E0107.getCode(), e.getCode());
        }
    }

    /**
     * 异常场景：参团占坑成功后 DB 落库抛出异常 -> TradeLockOrderService 必须调用 recoveryTeamStock 回补名额
     */
    @Test
    public void test_lock_service_db_error_triggers_recovery() throws Exception {
        Long activityId = 100123L;
        String userId = "vvd_user_04";
        String teamId = "team_rollback_001";
        String expectedStockKey = TradeLockRuleFilterFactory.generateTeamStockKey(activityId, teamId);
        String expectedRecoveryKey = TradeLockRuleFilterFactory.generateRecoveryTeamStockKey(activityId, teamId);

        when(repository.queryGroupBuyActivityEntityByActivityId(activityId))
            .thenReturn(buildActivity(activityId, ActivityStatusEnumVO.EFFECTIVE, -60_000L, 60_000L, 2));
        when(repository.queryOrderCountByActivityId(activityId, userId)).thenReturn(0);
        when(repository.occupyTeamStock(expectedStockKey, expectedRecoveryKey, 3, 15)).thenReturn(true);
        when(repository.lockMarketPayOrder(any(GroupBuyOrderAggregate.class)))
            .thenThrow(new AppException(ResponseCode.INDEX_EXCEPTION));

        TradeLockOrderService lockOrderService = new TradeLockOrderService();
        ReflectionTestUtils.setField(lockOrderService, "repository", repository);
        ReflectionTestUtils.setField(lockOrderService, "tradeRuleFilter", tradeRuleFilter);

        try {
            lockOrderService.lockMarketPayOrder(
                UserEntity.builder().userId(userId).build(),
                PayActivityEntity.builder().activityId(activityId).teamId(teamId).validTime(15).build(),
                PayDiscountEntity.builder().goodsId("9890001").build());
            fail("预期应向上抛出落库异常 INDEX_EXCEPTION");
        } catch (AppException e) {
            assertEquals(ResponseCode.INDEX_EXCEPTION.getCode(), e.getCode());
            verify(repository).recoveryTeamStock(expectedRecoveryKey, 15);
        }
    }

    /**
     * 异常场景：活动不存在 -> 拦截并抛出 E0002，且不触发下游限购查询
     */
    @Test
    public void test_apply_activity_not_found() throws Exception {
        Long activityId = 999999L;
        String userId = "vvd_user_01";
        when(repository.queryGroupBuyActivityEntityByActivityId(activityId)).thenReturn(null);

        try {
            tradeRuleFilter.apply(
                TradeLockRuleCommandEntity.builder().activityId(activityId).userId(userId).build(),
                new TradeLockRuleFilterFactory.DynamicContext());
            fail("预期应抛出活动不存在异常 E0002");
        } catch (AppException e) {
            assertEquals(ResponseCode.E0002.getCode(), e.getCode());
            verify(repository, never()).queryOrderCountByActivityId(activityId, userId);
        }
    }

    /**
     * 异常场景：活动状态为非生效（如创建/废弃） -> 拦截并抛出 E0101
     */
    @Test
    public void test_apply_activity_not_effective() throws Exception {
        Long activityId = 100123L;
        String userId = "vvd_user_01";
        when(repository.queryGroupBuyActivityEntityByActivityId(activityId))
            .thenReturn(buildActivity(activityId, ActivityStatusEnumVO.CREATE, -60_000L, 60_000L, 1));

        try {
            tradeRuleFilter.apply(
                TradeLockRuleCommandEntity.builder().activityId(activityId).userId(userId).build(),
                new TradeLockRuleFilterFactory.DynamicContext());
            fail("预期应抛出活动未生效异常 E0101");
        } catch (AppException e) {
            assertEquals(ResponseCode.E0101.getCode(), e.getCode());
            verify(repository, never()).queryOrderCountByActivityId(activityId, userId);
        }
    }

    /**
     * 异常场景：当前时间超出活动结束时间 -> 拦截并抛出 E0102
     */
    @Test
    public void test_apply_activity_expired() throws Exception {
        Long activityId = 100123L;
        String userId = "vvd_user_01";
        when(repository.queryGroupBuyActivityEntityByActivityId(activityId))
            .thenReturn(buildActivity(activityId, ActivityStatusEnumVO.EFFECTIVE, -120_000L, -60_000L, 1));

        try {
            tradeRuleFilter.apply(
                TradeLockRuleCommandEntity.builder().activityId(activityId).userId(userId).build(),
                new TradeLockRuleFilterFactory.DynamicContext());
            fail("预期应抛出活动不在有效时间范围内异常 E0102");
        } catch (AppException e) {
            assertEquals(ResponseCode.E0102.getCode(), e.getCode());
            verify(repository, never()).queryOrderCountByActivityId(activityId, userId);
        }
    }

    /**
     * 异常场景：用户已参与次数达到活动限购上限 -> 拦截并抛出 E0103
     */
    @Test
    public void test_apply_user_take_limit_reached() throws Exception {
        Long activityId = 100123L;
        String userId = "vvd_user_01";
        when(repository.queryGroupBuyActivityEntityByActivityId(activityId))
            .thenReturn(buildActivity(activityId, ActivityStatusEnumVO.EFFECTIVE, -60_000L, 60_000L, 1));
        when(repository.queryOrderCountByActivityId(activityId, userId)).thenReturn(1);

        try {
            tradeRuleFilter.apply(
                TradeLockRuleCommandEntity.builder().activityId(activityId).userId(userId).build(),
                new TradeLockRuleFilterFactory.DynamicContext());
            fail("预期应抛出参与次数已达上限异常 E0103");
        } catch (AppException e) {
            assertEquals(ResponseCode.E0103.getCode(), e.getCode());
        }
    }

    private GroupBuyActivityEntity buildActivity(Long activityId, ActivityStatusEnumVO status,
        long startOffsetMs, long endOffsetMs, Integer takeLimitCount) {
        long now = System.currentTimeMillis();
        return GroupBuyActivityEntity.builder()
            .activityId(activityId)
            .activityName("测试拼团活动")
            .status(status)
            .startTime(new Date(now + startOffsetMs))
            .endTime(new Date(now + endOffsetMs))
            .takeLimitCount(takeLimitCount)
            .target(3)
            .validTime(15)
            .build();
    }

}
