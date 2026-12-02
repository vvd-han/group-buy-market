package com.vvd.test.domain.trade;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.vvd.domain.trade.adapter.repository.ITradeRepository;
import com.vvd.domain.trade.model.aggregate.GroupBuyRefundAggregate;
import com.vvd.domain.trade.model.entity.GroupBuyTeamEntity;
import com.vvd.domain.trade.model.entity.MarketPayOrderEntity;
import com.vvd.domain.trade.model.entity.TradeRefundBehaviorEntity;
import com.vvd.domain.trade.model.entity.TradeRefundCommandEntity;
import com.vvd.domain.trade.model.entity.TradeRefundOrderEntity;
import com.vvd.domain.trade.model.valobj.TradeOrderStatusEnumVO;
import com.vvd.domain.trade.service.ITradeTaskService;
import com.vvd.domain.trade.service.refund.business.IRefundOrderStrategy;
import com.vvd.domain.trade.service.refund.business.impl.PaidTeam2RefundStrategy;
import com.vvd.domain.trade.service.refund.factory.TradeRefundRuleFilterFactory;
import com.vvd.domain.trade.service.refund.filter.DataNodeFilter;
import com.vvd.domain.trade.service.refund.filter.RefundOrderNodeFilter;
import com.vvd.domain.trade.service.refund.filter.UniqueRefundNodeFilter;
import com.vvd.types.design.framework.link.model2.chain.BusinessLinkedList;
import com.vvd.types.enums.GroupBuyOrderEnumVO;
import com.vvd.types.enums.ResponseCode;
import com.vvd.types.exception.AppException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ThreadPoolExecutor;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author hanjiazhi
 * @description 退单规则责任链与策略路由单元测试（验证空单拦截、幂等防重、3种状态矩阵路由及成团最后1单状态判断）
 * @create 2026/12/02 23:20
 */
public class TradeRefundRuleFilterTest {

    private ITradeRepository repository;
    private IRefundOrderStrategy unpaid2RefundStrategy;
    private IRefundOrderStrategy paid2RefundStrategy;
    private IRefundOrderStrategy paidTeam2RefundStrategy;
    private BusinessLinkedList<TradeRefundCommandEntity, TradeRefundRuleFilterFactory.DynamicContext, TradeRefundBehaviorEntity> chain;

    @Before
    public void setUp() {
        repository = mock(ITradeRepository.class);
        unpaid2RefundStrategy = mock(IRefundOrderStrategy.class);
        paid2RefundStrategy = mock(IRefundOrderStrategy.class);
        paidTeam2RefundStrategy = mock(IRefundOrderStrategy.class);

        DataNodeFilter dataNodeFilter = new DataNodeFilter();
        ReflectionTestUtils.setField(dataNodeFilter, "repository", repository);

        UniqueRefundNodeFilter uniqueRefundNodeFilter = new UniqueRefundNodeFilter();

        Map<String, IRefundOrderStrategy> strategyMap = new HashMap<>();
        strategyMap.put("unpaid2RefundStrategy", unpaid2RefundStrategy);
        strategyMap.put("paid2RefundStrategy", paid2RefundStrategy);
        strategyMap.put("paidTeam2RefundStrategy", paidTeam2RefundStrategy);

        RefundOrderNodeFilter refundOrderNodeFilter = new RefundOrderNodeFilter();
        ReflectionTestUtils.setField(refundOrderNodeFilter, "refundOrderStrategyMap", strategyMap);

        TradeRefundRuleFilterFactory factory = new TradeRefundRuleFilterFactory();
        chain = factory.tradeRefundRuleFilter(dataNodeFilter, uniqueRefundNodeFilter, refundOrderNodeFilter);
    }

    /**
     * 场景：订单不存在时，DataNodeFilter 应抛出 E0104 异常并中断责任链
     */
    @Test
    public void test_order_not_found_throws_E0104() throws Exception {
        when(repository.queryMarketPayOrderEntityByOutTradeNoForRefund("u1", "out_missing")).thenReturn(null);

        try {
            chain.apply(TradeRefundCommandEntity.builder().userId("u1").outTradeNo("out_missing").build(),
                new TradeRefundRuleFilterFactory.DynamicContext());
            fail("预期应抛出 AppException(E0104)");
        } catch (AppException e) {
            assertEquals(ResponseCode.E0104.getCode(), e.getCode());
        }

        verify(unpaid2RefundStrategy, never()).refundOrder(any());
        verify(paid2RefundStrategy, never()).refundOrder(any());
        verify(paidTeam2RefundStrategy, never()).refundOrder(any());
    }

    /**
     * 场景：订单已为 CLOSE(2) 时，UniqueRefundNodeFilter 应直接返回 REPEAT 幂等结果且不调用任何策略
     */
    @Test
    public void test_already_closed_order_returns_repeat() throws Exception {
        when(repository.queryMarketPayOrderEntityByOutTradeNoForRefund("u1", "out_closed")).thenReturn(
            MarketPayOrderEntity.builder()
                .teamId("t001")
                .orderId("ord_001")
                .tradeOrderStatusEnumVO(TradeOrderStatusEnumVO.CLOSE)
                .build());
        when(repository.queryGroupBuyTeamByTeamId("t001")).thenReturn(
            GroupBuyTeamEntity.builder()
                .teamId("t001")
                .activityId(100123L)
                .status(GroupBuyOrderEnumVO.PROGRESS)
                .build());

        TradeRefundBehaviorEntity result = chain.apply(
            TradeRefundCommandEntity.builder().userId("u1").outTradeNo("out_closed").build(),
            new TradeRefundRuleFilterFactory.DynamicContext());

        assertEquals(TradeRefundBehaviorEntity.TradeRefundBehaviorEnum.REPEAT, result.getTradeRefundBehaviorEnum());
        assertEquals("ord_001", result.getOrderId());
        verify(unpaid2RefundStrategy, never()).refundOrder(any());
        verify(paid2RefundStrategy, never()).refundOrder(any());
        verify(paidTeam2RefundStrategy, never()).refundOrder(any());
    }

    /**
     * 场景：PROGRESS + CREATE 应路由至 unpaid2RefundStrategy
     */
    @Test
    public void test_progress_create_routes_to_unpaid_strategy() throws Exception {
        mockOrderAndTeam("u1", "out_unpaid", TradeOrderStatusEnumVO.CREATE, GroupBuyOrderEnumVO.PROGRESS);

        TradeRefundBehaviorEntity result = chain.apply(
            TradeRefundCommandEntity.builder().userId("u1").outTradeNo("out_unpaid").build(),
            new TradeRefundRuleFilterFactory.DynamicContext());

        assertEquals(TradeRefundBehaviorEntity.TradeRefundBehaviorEnum.SUCCESS, result.getTradeRefundBehaviorEnum());
        verify(unpaid2RefundStrategy).refundOrder(any(TradeRefundOrderEntity.class));
        verify(paid2RefundStrategy, never()).refundOrder(any());
        verify(paidTeam2RefundStrategy, never()).refundOrder(any());
    }

    /**
     * 场景：PROGRESS + COMPLETE 应路由至 paid2RefundStrategy
     */
    @Test
    public void test_progress_complete_routes_to_paid_strategy() throws Exception {
        mockOrderAndTeam("u2", "out_paid", TradeOrderStatusEnumVO.COMPLETE, GroupBuyOrderEnumVO.PROGRESS);

        TradeRefundBehaviorEntity result = chain.apply(
            TradeRefundCommandEntity.builder().userId("u2").outTradeNo("out_paid").build(),
            new TradeRefundRuleFilterFactory.DynamicContext());

        assertEquals(TradeRefundBehaviorEntity.TradeRefundBehaviorEnum.SUCCESS, result.getTradeRefundBehaviorEnum());
        verify(paid2RefundStrategy).refundOrder(any(TradeRefundOrderEntity.class));
        verify(unpaid2RefundStrategy, never()).refundOrder(any());
        verify(paidTeam2RefundStrategy, never()).refundOrder(any());
    }

    /**
     * 场景：COMPLETE/COMPLETE_FAIL + COMPLETE 均应路由至 paidTeam2RefundStrategy
     */
    @Test
    public void test_formed_complete_routes_to_paid_team_strategy() throws Exception {
        mockOrderAndTeam("u3", "out_formed", TradeOrderStatusEnumVO.COMPLETE, GroupBuyOrderEnumVO.COMPLETE_FAIL);

        TradeRefundBehaviorEntity result = chain.apply(
            TradeRefundCommandEntity.builder().userId("u3").outTradeNo("out_formed").build(),
            new TradeRefundRuleFilterFactory.DynamicContext());

        assertEquals(TradeRefundBehaviorEntity.TradeRefundBehaviorEnum.SUCCESS, result.getTradeRefundBehaviorEnum());
        verify(paidTeam2RefundStrategy).refundOrder(any(TradeRefundOrderEntity.class));
        verify(unpaid2RefundStrategy, never()).refundOrder(any());
        verify(paid2RefundStrategy, never()).refundOrder(any());
    }

    /**
     * 场景：成团退单策略在 completeCount > 1 时传 COMPLETE_FAIL，在 completeCount == 1 时传 FAIL
     */
    @Test
    public void test_paid_team_strategy_status_transition() {
        PaidTeam2RefundStrategy strategy = new PaidTeam2RefundStrategy();
        ReflectionTestUtils.setField(strategy, "repository", repository);
        ReflectionTestUtils.setField(strategy, "tradeTaskService", mock(ITradeTaskService.class));
        ReflectionTestUtils.setField(strategy, "threadPoolExecutor", mock(ThreadPoolExecutor.class));

        TradeRefundOrderEntity refundOrder = TradeRefundOrderEntity.builder()
            .userId("u3").teamId("t999").activityId(100123L).orderId("ord_9").outTradeNo("out_9").build();

        // 1. 还有其他成员（completeCount = 2）-> COMPLETE_FAIL
        when(repository.queryGroupBuyTeamByTeamId("t999")).thenReturn(
            GroupBuyTeamEntity.builder().teamId("t999").completeCount(2).status(GroupBuyOrderEnumVO.COMPLETE).build());
        strategy.refundOrder(refundOrder);

        ArgumentCaptor<GroupBuyRefundAggregate> captor = ArgumentCaptor.forClass(GroupBuyRefundAggregate.class);
        verify(repository).paidTeam2Refund(captor.capture());
        assertEquals(GroupBuyOrderEnumVO.COMPLETE_FAIL, captor.getValue().getGroupBuyOrderEnumVO());

        // 2. 最后一笔有效单（completeCount = 1）-> FAIL
        ITradeRepository repo2 = mock(ITradeRepository.class);
        ReflectionTestUtils.setField(strategy, "repository", repo2);
        when(repo2.queryGroupBuyTeamByTeamId("t999")).thenReturn(
            GroupBuyTeamEntity.builder().teamId("t999").completeCount(1).status(GroupBuyOrderEnumVO.COMPLETE_FAIL).build());
        strategy.refundOrder(refundOrder);

        ArgumentCaptor<GroupBuyRefundAggregate> captor2 = ArgumentCaptor.forClass(GroupBuyRefundAggregate.class);
        verify(repo2).paidTeam2Refund(captor2.capture());
        assertEquals(GroupBuyOrderEnumVO.FAIL, captor2.getValue().getGroupBuyOrderEnumVO());
    }

    private void mockOrderAndTeam(String userId, String outTradeNo,
                                  TradeOrderStatusEnumVO orderStatus, GroupBuyOrderEnumVO teamStatus) {
        when(repository.queryMarketPayOrderEntityByOutTradeNoForRefund(userId, outTradeNo)).thenReturn(
            MarketPayOrderEntity.builder()
                .teamId("t001")
                .orderId("ord_001")
                .tradeOrderStatusEnumVO(orderStatus)
                .build());
        when(repository.queryGroupBuyTeamByTeamId("t001")).thenReturn(
            GroupBuyTeamEntity.builder()
                .teamId("t001")
                .activityId(100123L)
                .status(teamStatus)
                .build());
    }

}
