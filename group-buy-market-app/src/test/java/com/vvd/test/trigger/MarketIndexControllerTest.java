package com.vvd.test.trigger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.alibaba.fastjson.JSON;
import com.vvd.api.IMarketIndexService;
import com.vvd.api.IMarketTradeService;
import com.vvd.api.dto.GoodsMarketRequestDTO;
import com.vvd.api.dto.GoodsMarketResponseDTO;
import com.vvd.api.dto.SettlementMarketPayOrderRequestDTO;
import com.vvd.api.dto.SettlementMarketPayOrderResponseDTO;
import com.vvd.api.response.Response;
import com.vvd.domain.trade.model.entity.MarketPayOrderEntity;
import com.vvd.domain.trade.model.entity.PayActivityEntity;
import com.vvd.domain.trade.model.entity.PayDiscountEntity;
import com.vvd.domain.trade.model.entity.UserEntity;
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
 * @description C 端拼团营销首页聚合接口及 V1.0 正向全链路联调测试
 * @create 2026/12/01 14:24
 */
@Slf4j
@RunWith(SpringRunner.class)
@SpringBootTest
public class MarketIndexControllerTest {

    @Resource
    private IMarketIndexService marketIndexService;

    @Resource
    private ITradeLockOrderService tradeLockOrderService;

    @Resource
    private IMarketTradeService marketTradeService;

    /**
     * 校验倒计时格式化工具方法（正常倒计时、已结束、空时间边界）
     */
    @Test
    public void test_differenceDateTime2Str() {
        Date start = new Date(1_700_000_000_000L);
        Date end = new Date(1_700_000_000_000L + (1 * 3600 + 5 * 60 + 9) * 1000L);
        assertEquals("01:05:09", GoodsMarketResponseDTO.Team.differenceDateTime2Str(start, end));
        assertEquals("已结束", GoodsMarketResponseDTO.Team.differenceDateTime2Str(end, start));
        assertEquals("无效的时间", GoodsMarketResponseDTO.Team.differenceDateTime2Str(null, end));
    }

    /**
     * 人群不可见防护：非人群标签用户查询首页，应返回 E0002 且不抛空指针异常
     */
    @Test
    public void test_queryGroupBuyMarketConfig_invisible_user() {
        GoodsMarketRequestDTO req = new GoodsMarketRequestDTO();
        req.setUserId("not_in_crowd_user_" + RandomStringUtils.randomNumeric(4));
        req.setSource("s01");
        req.setChannel("c01");
        req.setGoodsId("9890001");

        Response<GoodsMarketResponseDTO> res = marketIndexService.queryGroupBuyMarketConfig(req);
        log.info("非人群用户首页查询结果: {}", JSON.toJSONString(res));
        assertEquals(ResponseCode.E0002.getCode(), res.getCode());
    }

    /**
     * V1.0 正向全链路闭环验收：
     * 首页试算看价格与基线统计 -> 开团锁单 -> 首页刷新看见进行中队伍与倒计时 -> 3人结算成团 -> 首页已成团数 +1
     */
    @Test
    public void test_v1_end_to_end_index_lock_settlement_and_stats() throws Exception {
        // 1. 人群内用户查询首页：校验试算价语义（originalPrice = deductionPrice + payPrice）并记录基线统计
        GoodsMarketRequestDTO indexReq = new GoodsMarketRequestDTO();
        indexReq.setUserId("xiaofuge");
        indexReq.setSource("s01");
        indexReq.setChannel("c01");
        indexReq.setGoodsId("9890001");

        Response<GoodsMarketResponseDTO> beforeRes = marketIndexService.queryGroupBuyMarketConfig(indexReq);
        log.info("V1.0 首页初始聚合响应: {}", JSON.toJSONString(beforeRes));
        assertEquals(ResponseCode.SUCCESS.getCode(), beforeRes.getCode());
        assertEquals(Long.valueOf(100123L), beforeRes.getData().getActivityId());

        GoodsMarketResponseDTO.Goods goods = beforeRes.getData().getGoods();
        assertNotNull(goods);
        assertNotNull(goods.getOriginalPrice());
        assertNotNull(goods.getDeductionPrice());
        assertNotNull(goods.getPayPrice());
        assertEquals(0, goods.getOriginalPrice().compareTo(goods.getDeductionPrice().add(goods.getPayPrice())));

        int beforeTeamCount = beforeRes.getData().getTeamStatistic().getAllTeamCount();
        int beforeCompleteCount = beforeRes.getData().getTeamStatistic().getAllTeamCompleteCount();

        // 2. 新用户开团锁单，创建 1 个进行中的 3 人团
        String suffix = RandomStringUtils.randomNumeric(4);
        String[] users = {"v1_u1_" + suffix, "v1_u2_" + suffix, "v1_u3_" + suffix};
        String[] outTradeNos = {
            RandomStringUtils.randomNumeric(12),
            RandomStringUtils.randomNumeric(12),
            RandomStringUtils.randomNumeric(12)
        };
        Date now = new Date();
        Date endTime = new Date(now.getTime() + 86_400_000L);

        MarketPayOrderEntity firstLock = tradeLockOrderService.lockMarketPayOrder(
            UserEntity.builder().userId(users[0]).build(),
            PayActivityEntity.builder()
                .teamId(null)
                .activityId(100123L)
                .activityName("V1联调活动")
                .startTime(now)
                .endTime(endTime)
                .targetCount(3)
                .validTime(15)
                .build(),
            PayDiscountEntity.builder()
                .source("s01")
                .channel("c01")
                .goodsId("9890001")
                .goodsName("测试商品")
                .originalPrice(goods.getOriginalPrice())
                .deductionPrice(goods.getDeductionPrice())
                .outTradeNo(outTradeNos[0])
                .build());
        String teamId = firstLock.getTeamId();
        assertNotNull(teamId);

        // 3. 刷新首页（间隔 > 1s 避开单用户 1 QPS 限流）：应能查到进行中的队伍（含有效 HH:mm:ss 倒计时），且总开团数 +1
        Thread.sleep(1100L);
        Response<GoodsMarketResponseDTO> midRes = marketIndexService.queryGroupBuyMarketConfig(indexReq);
        log.info("V1.0 开团后首页聚合响应: {}", JSON.toJSONString(midRes));
        assertEquals(ResponseCode.SUCCESS.getCode(), midRes.getCode());
        assertEquals(Integer.valueOf(beforeTeamCount + 1), midRes.getData().getTeamStatistic().getAllTeamCount());
        assertTrue(!midRes.getData().getTeamList().isEmpty());
        assertTrue(midRes.getData().getTeamList().get(0).getValidTimeCountdown().matches("\\d{2}:\\d{2}:\\d{2}"));

        // 4. 另外 2 人参团锁单，随后 3 人依次支付结算触发满员成团
        for (int i = 1; i < 3; i++) {
            tradeLockOrderService.lockMarketPayOrder(
                UserEntity.builder().userId(users[i]).build(),
                PayActivityEntity.builder()
                    .teamId(teamId)
                    .activityId(100123L)
                    .activityName("V1联调活动")
                    .startTime(now)
                    .endTime(endTime)
                    .targetCount(3)
                    .validTime(15)
                    .build(),
                PayDiscountEntity.builder()
                    .source("s01")
                    .channel("c01")
                    .goodsId("9890001")
                    .goodsName("测试商品")
                    .originalPrice(goods.getOriginalPrice())
                    .deductionPrice(goods.getDeductionPrice())
                    .outTradeNo(outTradeNos[i])
                    .build());
        }

        for (int i = 0; i < 3; i++) {
            SettlementMarketPayOrderRequestDTO settleReq = new SettlementMarketPayOrderRequestDTO();
            settleReq.setSource("s01");
            settleReq.setChannel("c01");
            settleReq.setUserId(users[i]);
            settleReq.setOutTradeNo(outTradeNos[i]);
            settleReq.setOutTradeTime(new Date());
            Response<SettlementMarketPayOrderResponseDTO> settleRes = marketTradeService.settlementMarketPayOrder(
                settleReq);
            assertEquals(ResponseCode.SUCCESS.getCode(), settleRes.getCode());
        }

        // 5. 成团后再查首页统计（间隔 > 1s 避开单用户 1 QPS 限流）：已成团数应精准 +1
        Thread.sleep(1100L);
        Response<GoodsMarketResponseDTO> afterRes = marketIndexService.queryGroupBuyMarketConfig(indexReq);
        log.info("V1.0 成团后首页统计: {}", JSON.toJSONString(afterRes.getData().getTeamStatistic()));
        assertEquals(Integer.valueOf(beforeCompleteCount + 1),
            afterRes.getData().getTeamStatistic().getAllTeamCompleteCount());
    }

}
