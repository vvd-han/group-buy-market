package com.vvd.test.domain.trade;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.fail;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.vvd.domain.trade.adapter.repository.ITradeRepository;
import com.vvd.domain.trade.model.entity.GroupBuyTeamEntity;
import com.vvd.domain.trade.model.entity.MarketPayOrderEntity;
import com.vvd.domain.trade.model.entity.TradeSettlementRuleCommandEntity;
import com.vvd.domain.trade.model.entity.TradeSettlementRuleFilterBackEntity;
import com.vvd.domain.trade.model.valobj.TradeOrderStatusEnumVO;
import com.vvd.domain.trade.service.settlement.factory.TradeSettlementRuleFilterFactory;
import com.vvd.domain.trade.service.settlement.filter.EndRuleFilter;
import com.vvd.domain.trade.service.settlement.filter.OutTradeNoRuleFilter;
import com.vvd.domain.trade.service.settlement.filter.SCRuleFilter;
import com.vvd.domain.trade.service.settlement.filter.SettableRuleFilter;
import com.vvd.types.design.framework.link.model2.chain.BusinessLinkedList;
import com.vvd.types.enums.GroupBuyOrderEnumVO;
import com.vvd.types.enums.ResponseCode;
import com.vvd.types.exception.AppException;
import java.util.Date;
import org.junit.Before;
import org.junit.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author hanjiazhi
 * @description 拼团结算规则责任链单元测试（覆盖4节点正常通关与各类规则拦截场景）
 * @create 2026/11/29 21:40
 */
public class TradeSettlementRuleFilterTest {

    private ITradeRepository repository;

    private BusinessLinkedList<TradeSettlementRuleCommandEntity, TradeSettlementRuleFilterFactory.DynamicContext, TradeSettlementRuleFilterBackEntity> tradeSettlementRuleFilter;

    @Before
    public void setUp() {
        repository = mock(ITradeRepository.class);

        // 组装4节点结算责任链并注入 Mock 仓储，纯内存验证所有校验逻辑
        SCRuleFilter scRuleFilter = new SCRuleFilter();
        OutTradeNoRuleFilter outTradeNoRuleFilter = new OutTradeNoRuleFilter();
        SettableRuleFilter settableRuleFilter = new SettableRuleFilter();
        EndRuleFilter endRuleFilter = new EndRuleFilter();

        ReflectionTestUtils.setField(scRuleFilter, "repository", repository);
        ReflectionTestUtils.setField(outTradeNoRuleFilter, "repository", repository);
        ReflectionTestUtils.setField(settableRuleFilter, "repository", repository);

        TradeSettlementRuleFilterFactory factory = new TradeSettlementRuleFilterFactory();
        tradeSettlementRuleFilter = factory.tradeSettlementRuleFilter(
            scRuleFilter, outTradeNoRuleFilter, settableRuleFilter, endRuleFilter);
    }

    /**
     * 正常场景：渠道未拉黑 + 存在有效锁单 + 支付时间在截止时间之前 -> 返回拼团主单快照
     */
    @Test
    public void test_apply_success() throws Exception {
        String userId = "vvd_user_01";
        String outTradeNo = "888000000001";
        String teamId = "10000001";
        long now = System.currentTimeMillis();

        when(repository.isSCBlackIntercept("s01", "c01")).thenReturn(false);
        when(repository.queryMarketPayOrderEntityByOutTradeNo(userId, outTradeNo)).thenReturn(
            MarketPayOrderEntity.builder()
                .teamId(teamId)
                .orderId("900000000001")
                .tradeOrderStatusEnumVO(TradeOrderStatusEnumVO.CREATE)
                .build());
        when(repository.queryGroupBuyTeamByTeamId(teamId)).thenReturn(
            GroupBuyTeamEntity.builder()
                .teamId(teamId)
                .activityId(100123L)
                .targetCount(3)
                .completeCount(1)
                .lockCount(3)
                .status(GroupBuyOrderEnumVO.PROGRESS)
                .validStartTime(new Date(now - 60_000L))
                .validEndTime(new Date(now + 600_000L))
                .notifyUrl("http://127.0.0.1:8091/api/v1/test/group_buy_notify")
                .build());

        TradeSettlementRuleFilterBackEntity back = tradeSettlementRuleFilter.apply(
            TradeSettlementRuleCommandEntity.builder()
                .source("s01")
                .channel("c01")
                .userId(userId)
                .outTradeNo(outTradeNo)
                .outTradeTime(new Date(now))
                .build(),
            new TradeSettlementRuleFilterFactory.DynamicContext());

        assertNotNull(back);
        assertEquals(teamId, back.getTeamId());
        assertEquals(Long.valueOf(100123L), back.getActivityId());
        assertEquals(Integer.valueOf(3), back.getTargetCount());
        assertEquals(Integer.valueOf(1), back.getCompleteCount());
    }

    /**
     * 异常场景：命中 SC 渠道黑名单 -> 拦截并抛出 E0105，且不触发下游锁单查库
     */
    @Test
    public void test_apply_sc_blacklist_intercept() throws Exception {
        String userId = "vvd_user_01";
        String outTradeNo = "888000000002";
        when(repository.isSCBlackIntercept("s02", "c02")).thenReturn(true);

        try {
            tradeSettlementRuleFilter.apply(
                TradeSettlementRuleCommandEntity.builder()
                    .source("s02")
                    .channel("c02")
                    .userId(userId)
                    .outTradeNo(outTradeNo)
                    .outTradeTime(new Date())
                    .build(),
                new TradeSettlementRuleFilterFactory.DynamicContext());
            fail("预期应抛出渠道黑名单异常 E0105");
        } catch (AppException e) {
            assertEquals(ResponseCode.E0105.getCode(), e.getCode());
            verify(repository, never()).queryMarketPayOrderEntityByOutTradeNo(userId, outTradeNo);
        }
    }

    /**
     * 异常场景：外部单号不存在或已结算/已退单 -> 拦截并抛出 E0104，且不查拼团主单
     */
    @Test
    public void test_apply_out_trade_no_not_found() throws Exception {
        String userId = "vvd_user_01";
        String outTradeNo = "888000000003";
        when(repository.isSCBlackIntercept("s01", "c01")).thenReturn(false);
        when(repository.queryMarketPayOrderEntityByOutTradeNo(userId, outTradeNo)).thenReturn(null);

        try {
            tradeSettlementRuleFilter.apply(
                TradeSettlementRuleCommandEntity.builder()
                    .source("s01")
                    .channel("c01")
                    .userId(userId)
                    .outTradeNo(outTradeNo)
                    .outTradeTime(new Date())
                    .build(),
                new TradeSettlementRuleFilterFactory.DynamicContext());
            fail("预期应抛出外部交易单号不存在异常 E0104");
        } catch (AppException e) {
            assertEquals(ResponseCode.E0104.getCode(), e.getCode());
        }
    }

    /**
     * 异常场景：外部支付完成时间超过拼团有效截止时间 -> 拦截并抛出 E0106
     */
    @Test
    public void test_apply_out_trade_time_expired() throws Exception {
        String userId = "vvd_user_01";
        String outTradeNo = "888000000004";
        String teamId = "10000002";
        long now = System.currentTimeMillis();

        when(repository.isSCBlackIntercept("s01", "c01")).thenReturn(false);
        when(repository.queryMarketPayOrderEntityByOutTradeNo(userId, outTradeNo)).thenReturn(
            MarketPayOrderEntity.builder()
                .teamId(teamId)
                .orderId("900000000004")
                .tradeOrderStatusEnumVO(TradeOrderStatusEnumVO.CREATE)
                .build());
        when(repository.queryGroupBuyTeamByTeamId(teamId)).thenReturn(
            GroupBuyTeamEntity.builder()
                .teamId(teamId)
                .activityId(100123L)
                .targetCount(3)
                .completeCount(0)
                .lockCount(1)
                .status(GroupBuyOrderEnumVO.PROGRESS)
                .validStartTime(new Date(now - 1_800_000L))
                .validEndTime(new Date(now - 60_000L))
                .build());

        try {
            tradeSettlementRuleFilter.apply(
                TradeSettlementRuleCommandEntity.builder()
                    .source("s01")
                    .channel("c01")
                    .userId(userId)
                    .outTradeNo(outTradeNo)
                    .outTradeTime(new Date(now))
                    .build(),
                new TradeSettlementRuleFilterFactory.DynamicContext());
            fail("预期应抛出交易时间超出拼团有效期异常 E0106");
        } catch (AppException e) {
            assertEquals(ResponseCode.E0106.getCode(), e.getCode());
        }
    }

}
