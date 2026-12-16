package com.vvd.test.trigger;


import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import com.alibaba.fastjson.JSON;
import com.vvd.api.IMarketTradeService;
import com.vvd.api.dto.LockMarketPayOrderRequestDTO;
import com.vvd.api.dto.LockMarketPayOrderResponseDTO;
import com.vvd.api.response.Response;
import com.vvd.domain.trade.adapter.repository.ITradeRepository;
import com.vvd.domain.trade.model.entity.GroupBuyTeamEntity;
import com.vvd.domain.trade.model.entity.MarketPayOrderEntity;
import com.vvd.domain.trade.model.entity.PayActivityEntity;
import com.vvd.domain.trade.model.entity.PayDiscountEntity;
import com.vvd.domain.trade.model.entity.UserEntity;
import com.vvd.domain.trade.model.valobj.NotifyConfigVO;
import com.vvd.domain.trade.model.valobj.NotifyTypeEnumVO;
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
 * @author Fuzhengwei bugstack.cn @小傅哥
 * @description 营销交易服务
 * @create 2025-01-11 14:20
 */
@Slf4j
@RunWith(SpringRunner.class)
@SpringBootTest
public class MarketTradeControllerTest {

    @Resource
    private IMarketTradeService marketTradeService;

    @Resource
    private ITradeLockOrderService tradeLockOrderService;

    @Resource
    private ITradeRepository tradeRepository;

    @Test
    public void test_lockMarketPayOrder() {
        LockMarketPayOrderRequestDTO lockMarketPayOrderRequestDTO = new LockMarketPayOrderRequestDTO();
        lockMarketPayOrderRequestDTO.setUserId("xiaofuge");
        lockMarketPayOrderRequestDTO.setTeamId(null);
        lockMarketPayOrderRequestDTO.setActivityId(100123L);
        lockMarketPayOrderRequestDTO.setGoodsId("9890001");
        lockMarketPayOrderRequestDTO.setSource("s01");
        lockMarketPayOrderRequestDTO.setChannel("c01");
        lockMarketPayOrderRequestDTO.setOutTradeNo(RandomStringUtils.randomNumeric(12));
        lockMarketPayOrderRequestDTO.setNotifyUrl("http://127.0.0.1:8091/api/v1/test/group_buy_notify");

        Response<LockMarketPayOrderResponseDTO> lockMarketPayOrderResponseDTOResponse = marketTradeService.lockMarketPayOrder(
            lockMarketPayOrderRequestDTO);

        log.info("测试结果 req:{} res:{}", JSON.toJSONString(lockMarketPayOrderRequestDTO),
            JSON.toJSONString(lockMarketPayOrderResponseDTOResponse));
    }

    @Test
    public void test_lockMarketPayOrder_teamId_not_null() {
        LockMarketPayOrderRequestDTO lockMarketPayOrderRequestDTO = new LockMarketPayOrderRequestDTO();
        lockMarketPayOrderRequestDTO.setUserId("xiaofuge");
        lockMarketPayOrderRequestDTO.setTeamId("42902031");
        lockMarketPayOrderRequestDTO.setActivityId(100123L);
        lockMarketPayOrderRequestDTO.setGoodsId("9890001");
        lockMarketPayOrderRequestDTO.setSource("s01");
        lockMarketPayOrderRequestDTO.setChannel("c01");
        lockMarketPayOrderRequestDTO.setOutTradeNo(RandomStringUtils.randomNumeric(12));
        lockMarketPayOrderRequestDTO.setNotifyMQ();

        Response<LockMarketPayOrderResponseDTO> lockMarketPayOrderResponseDTOResponse = marketTradeService.lockMarketPayOrder(
            lockMarketPayOrderRequestDTO);

        log.info("测试结果 req:{} res:{}", JSON.toJSONString(lockMarketPayOrderRequestDTO),
            JSON.toJSONString(lockMarketPayOrderResponseDTOResponse));
    }

    /**
     * 验证 v3.0 锁单回调配置校验（HTTP 缺 URL 返回 ILLEGAL_PARAMETER）及 payPrice/NotifyConfigVO 完整透传落库
     */
    @Test
    public void test_lock_pay_price_and_notify_config_roundtrip() throws Exception {
        // 1. 显式配置 HTTP 但缺少 notifyUrl -> 参数校验拦截 0002
        LockMarketPayOrderRequestDTO badReq = new LockMarketPayOrderRequestDTO();
        badReq.setUserId("v3_bad_" + RandomStringUtils.randomNumeric(5));
        badReq.setActivityId(100123L);
        badReq.setGoodsId("9890001");
        badReq.setSource("s01");
        badReq.setChannel("c01");
        badReq.setOutTradeNo("BAD" + RandomStringUtils.randomNumeric(9));
        badReq.setNotifyUrl("");
        Response<LockMarketPayOrderResponseDTO> badRes = marketTradeService.lockMarketPayOrder(badReq);
        assertEquals(ResponseCode.ILLEGAL_PARAMETER.getCode(), badRes.getCode());

        // 2. 锁单透传真实 payPrice 与 HTTP 回调配置 -> 落库后可完整读回 originalPrice/payPrice/notifyConfigVO
        String userId = "v3_u_" + RandomStringUtils.randomNumeric(6);
        String outTradeNo = "V3L" + RandomStringUtils.randomNumeric(9);
        String callbackUrl = "http://127.0.0.1:8091/api/v1/test/group_buy_notify";
        Date now = new Date();
        MarketPayOrderEntity locked = tradeLockOrderService.lockMarketPayOrder(
            UserEntity.builder().userId(userId).build(),
            PayActivityEntity.builder()
                .activityId(100123L)
                .activityName("v3对齐验证")
                .startTime(now)
                .endTime(new Date(now.getTime() + 86_400_000L))
                .targetCount(3)
                .validTime(15)
                .build(),
            PayDiscountEntity.builder()
                .source("s01")
                .channel("c01")
                .goodsId("9890001")
                .goodsName("测试商品")
                .originalPrice(new BigDecimal("100.00"))
                .deductionPrice(new BigDecimal("10.00"))
                .payPrice(new BigDecimal("90.00"))
                .outTradeNo(outTradeNo)
                .notifyConfigVO(NotifyConfigVO.builder()
                    .notifyType(NotifyTypeEnumVO.HTTP)
                    .notifyUrl(callbackUrl)
                    .build())
                .build());

        assertNotNull(locked.getTeamId());
        assertEquals(0, new BigDecimal("100.00").compareTo(locked.getOriginalPrice()));
        assertEquals(0, new BigDecimal("10.00").compareTo(locked.getDeductionPrice()));
        assertEquals(0, new BigDecimal("90.00").compareTo(locked.getPayPrice()));

        MarketPayOrderEntity queriedOrder = tradeLockOrderService.queryNoPayMarketPayOrderByOutTradeNo(userId, outTradeNo);
        assertNotNull(queriedOrder);
        assertEquals(0, new BigDecimal("90.00").compareTo(queriedOrder.getPayPrice()));

        GroupBuyTeamEntity queriedTeam = tradeRepository.queryGroupBuyTeamByTeamId(locked.getTeamId());
        assertNotNull(queriedTeam);
        assertEquals(NotifyTypeEnumVO.HTTP, queriedTeam.getNotifyConfigVO().getNotifyType());
        assertEquals(callbackUrl, queriedTeam.getNotifyConfigVO().getNotifyUrl());
    }

}
