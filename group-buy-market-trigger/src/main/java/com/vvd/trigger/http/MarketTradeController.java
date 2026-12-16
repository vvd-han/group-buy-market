package com.vvd.trigger.http;

import com.alibaba.fastjson.JSON;
import com.vvd.api.IMarketTradeService;
import com.vvd.api.dto.LockMarketPayOrderRequestDTO;
import com.vvd.api.dto.LockMarketPayOrderResponseDTO;
import com.vvd.api.dto.SettlementMarketPayOrderRequestDTO;
import com.vvd.api.dto.SettlementMarketPayOrderResponseDTO;
import com.vvd.api.response.Response;
import com.vvd.domain.activity.model.entity.MarketProductEntity;
import com.vvd.domain.activity.model.entity.TrialBalanceEntity;
import com.vvd.domain.activity.model.valobj.GroupBuyActivityDiscountVO;
import com.vvd.domain.activity.service.IIndexGroupBuyMarketService;
import com.vvd.domain.trade.model.entity.MarketPayOrderEntity;
import com.vvd.domain.trade.model.entity.PayActivityEntity;
import com.vvd.domain.trade.model.entity.PayDiscountEntity;
import com.vvd.domain.trade.model.entity.TradePaySettlementEntity;
import com.vvd.domain.trade.model.entity.TradePaySuccessEntity;
import com.vvd.domain.trade.model.entity.UserEntity;
import com.vvd.domain.trade.model.valobj.GroupBuyProgressVO;
import com.vvd.domain.trade.model.valobj.NotifyConfigVO;
import com.vvd.domain.trade.model.valobj.NotifyTypeEnumVO;
import com.vvd.domain.trade.service.ITradeLockOrderService;
import com.vvd.domain.trade.service.ITradeSettlementOrderService;
import com.vvd.api.dto.RefundMarketPayOrderRequestDTO;
import com.vvd.api.dto.RefundMarketPayOrderResponseDTO;
import com.vvd.domain.trade.model.entity.TradeRefundBehaviorEntity;
import com.vvd.domain.trade.model.entity.TradeRefundCommandEntity;
import com.vvd.domain.trade.service.ITradeRefundOrderService;

import com.vvd.types.enums.ResponseCode;
import com.vvd.types.exception.AppException;
import java.util.Objects;
import javax.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

/**
 * @author hanjiazhi
 * @description
 * @create 2026/11/26 22:10
 */
@Slf4j
@RestController()
@CrossOrigin("*")
@RequestMapping("/api/v1/gbm/trade/")
public class MarketTradeController implements IMarketTradeService {

    @Resource
    private IIndexGroupBuyMarketService indexGroupBuyMarketService;

    @Resource
    private ITradeLockOrderService tradeLockOrderService;

    @Resource
    private ITradeSettlementOrderService tradeSettlementOrderService;

    @Resource
    private ITradeRefundOrderService tradeRefundOrderService;


    @RequestMapping(value = "lock_market_pay_order", method = RequestMethod.POST)
    @Override
    public Response<LockMarketPayOrderResponseDTO> lockMarketPayOrder(
        @RequestBody LockMarketPayOrderRequestDTO lockMarketPayOrderRequestDTO) {
        try {
            if (null == lockMarketPayOrderRequestDTO) {
                return Response.<LockMarketPayOrderResponseDTO>builder()
                    .code(ResponseCode.ILLEGAL_PARAMETER.getCode())
                    .info(ResponseCode.ILLEGAL_PARAMETER.getInfo())
                    .build();
            }

            // 参数
            String userId = lockMarketPayOrderRequestDTO.getUserId();
            String source = lockMarketPayOrderRequestDTO.getSource();
            String channel = lockMarketPayOrderRequestDTO.getChannel();
            String goodsId = lockMarketPayOrderRequestDTO.getGoodsId();
            Long activityId = lockMarketPayOrderRequestDTO.getActivityId();
            String outTradeNo = lockMarketPayOrderRequestDTO.getOutTradeNo();
            String teamId = lockMarketPayOrderRequestDTO.getTeamId();
            LockMarketPayOrderRequestDTO.NotifyConfigVO notifyConfigReq = lockMarketPayOrderRequestDTO.getNotifyConfigVO();

            log.info("营销交易锁单:{} LockMarketPayOrderRequestDTO:{}", userId,
                JSON.toJSONString(lockMarketPayOrderRequestDTO));

            if (StringUtils.isBlank(userId) || StringUtils.isBlank(source) || StringUtils.isBlank(channel)
                || StringUtils.isBlank(goodsId) || StringUtils.isBlank(outTradeNo) || null == activityId) {
                return Response.<LockMarketPayOrderResponseDTO>builder()
                    .code(ResponseCode.ILLEGAL_PARAMETER.getCode())
                    .info(ResponseCode.ILLEGAL_PARAMETER.getInfo())
                    .build();
            }
            // 若显式传入 HTTP 回调模式但未填回调 URL，拦截为非法参数
            if (null != notifyConfigReq
                && NotifyTypeEnumVO.HTTP.getCode().equalsIgnoreCase(notifyConfigReq.getNotifyType())
                && StringUtils.isBlank(notifyConfigReq.getNotifyUrl())) {
                return Response.<LockMarketPayOrderResponseDTO>builder()
                    .code(ResponseCode.ILLEGAL_PARAMETER.getCode())
                    .info(ResponseCode.ILLEGAL_PARAMETER.getInfo())
                    .build();
            }
            // 查询 outTradeNo 是否已经存在交易记录
            MarketPayOrderEntity marketPayOrderEntity = tradeLockOrderService.queryNoPayMarketPayOrderByOutTradeNo(
                userId,
                outTradeNo);
            if (null != marketPayOrderEntity) {
                LockMarketPayOrderResponseDTO lockMarketPayOrderResponseDTO = LockMarketPayOrderResponseDTO.builder()
                    .orderId(marketPayOrderEntity.getOrderId())
                    .originalPrice(marketPayOrderEntity.getOriginalPrice())
                    .deductionPrice(marketPayOrderEntity.getDeductionPrice())
                    .payPrice(marketPayOrderEntity.getPayPrice())
                    .tradeOrderStatus(marketPayOrderEntity.getTradeOrderStatusEnumVO().getCode())
                    .teamId(marketPayOrderEntity.getTeamId())
                    .build();

                log.info("交易锁单记录(存在):{} marketPayOrderEntity:{}", userId,
                    JSON.toJSONString(marketPayOrderEntity));
                return Response.<LockMarketPayOrderResponseDTO>builder()
                    .code(ResponseCode.SUCCESS.getCode())
                    .info(ResponseCode.SUCCESS.getInfo())
                    .data(lockMarketPayOrderResponseDTO)
                    .build();
            }

            // 判断拼团锁单是否完成了目标
            if (StringUtils.isNotBlank(teamId)) {
                GroupBuyProgressVO groupBuyProgressVO = tradeLockOrderService.queryGroupBuyProgress(teamId);
                if (null != groupBuyProgressVO && Objects.equals(groupBuyProgressVO.getTargetCount(),
                    groupBuyProgressVO.getLockCount())) {
                    log.info("交易锁单拦截-拼单目标已达成:{} {}", userId, teamId);
                    return Response.<LockMarketPayOrderResponseDTO>builder()
                        .code(ResponseCode.E0012.getCode())
                        .info(ResponseCode.E0012.getInfo())
                        .build();
                }
            }

            // 营销优惠试算
            TrialBalanceEntity trialBalanceEntity = indexGroupBuyMarketService.indexMarketTrial(
                MarketProductEntity.builder()
                    .userId(userId)
                    .source(source)
                    .channel(channel)
                    .goodsId(goodsId)
                    .activityId(activityId)
                    .build());

            // 校验人群可见与可参与状态，避免空活动配置导致空指针
            if (null == trialBalanceEntity
                || !Boolean.TRUE.equals(trialBalanceEntity.getIsVisible())
                || !Boolean.TRUE.equals(trialBalanceEntity.getIsEnable())
                || null == trialBalanceEntity.getGroupBuyActivityDiscountVO()) {
                log.info("交易锁单拦截-用户不满足活动可见或参与条件:{} activityId:{}", userId, activityId);
                return Response.<LockMarketPayOrderResponseDTO>builder()
                    .code(ResponseCode.E0002.getCode())
                    .info(ResponseCode.E0002.getInfo())
                    .build();
            }

            GroupBuyActivityDiscountVO groupBuyActivityDiscountVO = trialBalanceEntity.getGroupBuyActivityDiscountVO();

            // 组装回调配置（兼容未显式传 notifyConfigVO 的历史调用方，默认使用 MQ 通道）
            NotifyConfigVO notifyConfigVO = null == notifyConfigReq
                ? NotifyConfigVO.builder().notifyType(NotifyTypeEnumVO.MQ).build()
                : NotifyConfigVO.builder()
                    .notifyType(StringUtils.isBlank(notifyConfigReq.getNotifyType())
                        ? NotifyTypeEnumVO.MQ
                        : NotifyTypeEnumVO.valueOf(notifyConfigReq.getNotifyType().toUpperCase()))
                    .notifyMQ(notifyConfigReq.getNotifyMQ())
                    .notifyUrl(notifyConfigReq.getNotifyUrl())
                    .build();

            // 锁单
            marketPayOrderEntity = tradeLockOrderService.lockMarketPayOrder(
                UserEntity.builder().userId(userId).build(),
                PayActivityEntity.builder()
                    .teamId(teamId)
                    .activityId(activityId)
                    .activityName(groupBuyActivityDiscountVO.getActivityName())
                    .startTime(groupBuyActivityDiscountVO.getStartTime())
                    .endTime(groupBuyActivityDiscountVO.getEndTime())
                    .targetCount(groupBuyActivityDiscountVO.getTarget())
                    .validTime(groupBuyActivityDiscountVO.getValidTime())
                    .build(),

                PayDiscountEntity.builder()
                    .source(source)
                    .channel(channel)
                    .goodsId(goodsId)
                    .goodsName(trialBalanceEntity.getGoodsName())
                    .originalPrice(trialBalanceEntity.getOriginalPrice())
                    .deductionPrice(trialBalanceEntity.getDeductionPrice())
                    .payPrice(trialBalanceEntity.getPayPrice())
                    .outTradeNo(outTradeNo)
                    .notifyConfigVO(notifyConfigVO)
                    .build());

            log.info("交易锁单记录(新):{} marketPayOrderEntity:{}", userId, JSON.toJSONString(marketPayOrderEntity));

            // 返回结果
            return Response.<LockMarketPayOrderResponseDTO>builder()
                .code(ResponseCode.SUCCESS.getCode())
                .info(ResponseCode.SUCCESS.getInfo())
                .data(LockMarketPayOrderResponseDTO.builder()
                    .orderId(marketPayOrderEntity.getOrderId())
                    .originalPrice(marketPayOrderEntity.getOriginalPrice())
                    .deductionPrice(marketPayOrderEntity.getDeductionPrice())
                    .payPrice(marketPayOrderEntity.getPayPrice())
                    .tradeOrderStatus(marketPayOrderEntity.getTradeOrderStatusEnumVO().getCode())
                    .teamId(marketPayOrderEntity.getTeamId())
                    .build())
                .build();
        } catch (AppException e) {
            log.error("营销交易锁单业务异常:{} LockMarketPayOrderRequestDTO:{}",
                lockMarketPayOrderRequestDTO.getUserId(), JSON.toJSONString(lockMarketPayOrderRequestDTO), e);
            return Response.<LockMarketPayOrderResponseDTO>builder()
                .code(e.getCode())
                .info(e.getInfo())
                .build();
        } catch (Exception e) {
            log.error("营销交易锁单服务失败:{} LockMarketPayOrderRequestDTO:{}",
                lockMarketPayOrderRequestDTO.getUserId(), JSON.toJSONString(lockMarketPayOrderRequestDTO), e);
            return Response.<LockMarketPayOrderResponseDTO>builder()
                .code(ResponseCode.UN_ERROR.getCode())
                .info(ResponseCode.UN_ERROR.getInfo())
                .build();
        }
    }

    /**
     * 营销交易结算 HTTP 接口：校验参数 -> 调用结算领域服务 -> 包装统一响应返回
     *
     * @param requestDTO 结算请求参数
     * @return 结算响应结果
     */
    @RequestMapping(value = "settlement_market_pay_order", method = RequestMethod.POST)
    @Override
    public Response<SettlementMarketPayOrderResponseDTO> settlementMarketPayOrder(
        @RequestBody SettlementMarketPayOrderRequestDTO requestDTO) {
        try {
            if (null == requestDTO) {
                return Response.<SettlementMarketPayOrderResponseDTO>builder()
                    .code(ResponseCode.ILLEGAL_PARAMETER.getCode())
                    .info(ResponseCode.ILLEGAL_PARAMETER.getInfo())
                    .build();
            }

            log.info("营销交易组队结算开始:{} outTradeNo:{}", requestDTO.getUserId(), requestDTO.getOutTradeNo());

            // 校验必填参数，防止空参数穿透到领域层责任链
            if (StringUtils.isBlank(requestDTO.getUserId()) || StringUtils.isBlank(requestDTO.getSource())
                || StringUtils.isBlank(requestDTO.getChannel()) || StringUtils.isBlank(requestDTO.getOutTradeNo())
                || null == requestDTO.getOutTradeTime()) {
                return Response.<SettlementMarketPayOrderResponseDTO>builder()
                    .code(ResponseCode.ILLEGAL_PARAMETER.getCode())
                    .info(ResponseCode.ILLEGAL_PARAMETER.getInfo())
                    .build();
            }

            // 调用交易结算领域服务执行规则校验与事务落库
            TradePaySettlementEntity tradePaySettlementEntity = tradeSettlementOrderService.settlementMarketPayOrder(
                TradePaySuccessEntity.builder()
                    .source(requestDTO.getSource())
                    .channel(requestDTO.getChannel())
                    .userId(requestDTO.getUserId())
                    .outTradeNo(requestDTO.getOutTradeNo())
                    .outTradeTime(requestDTO.getOutTradeTime())
                    .build());

            SettlementMarketPayOrderResponseDTO responseDTO = SettlementMarketPayOrderResponseDTO.builder()
                .userId(tradePaySettlementEntity.getUserId())
                .teamId(tradePaySettlementEntity.getTeamId())
                .activityId(tradePaySettlementEntity.getActivityId())
                .outTradeNo(tradePaySettlementEntity.getOutTradeNo())
                .build();

            log.info("营销交易组队结算完成:{} outTradeNo:{} response:{}",
                requestDTO.getUserId(), requestDTO.getOutTradeNo(), JSON.toJSONString(responseDTO));

            return Response.<SettlementMarketPayOrderResponseDTO>builder()
                .code(ResponseCode.SUCCESS.getCode())
                .info(ResponseCode.SUCCESS.getInfo())
                .data(responseDTO)
                .build();
        } catch (AppException e) {
            log.error("营销交易组队结算业务异常:{} requestDTO:{}", requestDTO.getUserId(),
                JSON.toJSONString(requestDTO), e);
            return Response.<SettlementMarketPayOrderResponseDTO>builder()
                .code(e.getCode())
                .info(e.getInfo())
                .build();
        } catch (Exception e) {
            log.error("营销交易组队结算服务失败:{} requestDTO:{}", requestDTO.getUserId(),
                JSON.toJSONString(requestDTO), e);
            return Response.<SettlementMarketPayOrderResponseDTO>builder()
                .code(ResponseCode.UN_ERROR.getCode())
                .info(ResponseCode.UN_ERROR.getInfo())
                .build();
        }
    }

    /**
     * 营销拼团退单 HTTP 接口：校验必填参数 -> 调用退单责任链 -> 包装行为状态（SUCCESS/REPEAT）返回
     *
     * @param requestDTO 退单请求参数
     * @return 退单响应结果
     */
    @RequestMapping(value = "refund_market_pay_order", method = RequestMethod.POST)
    @Override
    public Response<RefundMarketPayOrderResponseDTO> refundMarketPayOrder(
        @RequestBody RefundMarketPayOrderRequestDTO requestDTO) {
        try {
            if (null == requestDTO) {
                return Response.<RefundMarketPayOrderResponseDTO>builder()
                    .code(ResponseCode.ILLEGAL_PARAMETER.getCode())
                    .info(ResponseCode.ILLEGAL_PARAMETER.getInfo())
                    .build();
            }

            log.info("营销拼团退单开始:{} outTradeNo:{}", requestDTO.getUserId(), requestDTO.getOutTradeNo());

            // 校验必填参数，防止空参数穿透至领域层责任链
            if (StringUtils.isBlank(requestDTO.getUserId()) || StringUtils.isBlank(requestDTO.getOutTradeNo())
                || StringUtils.isBlank(requestDTO.getSource()) || StringUtils.isBlank(requestDTO.getChannel())) {
                return Response.<RefundMarketPayOrderResponseDTO>builder()
                    .code(ResponseCode.ILLEGAL_PARAMETER.getCode())
                    .info(ResponseCode.ILLEGAL_PARAMETER.getInfo())
                    .build();
            }

            // 1. 执行退单领域服务（内部走数据加载 -> 幂等防重 -> 3大策略路由）
            TradeRefundBehaviorEntity tradeRefundBehaviorEntity = tradeRefundOrderService.refundOrder(
                TradeRefundCommandEntity.builder()
                    .userId(requestDTO.getUserId())
                    .outTradeNo(requestDTO.getOutTradeNo())
                    .source(requestDTO.getSource())
                    .channel(requestDTO.getChannel())
                    .build());

            RefundMarketPayOrderResponseDTO responseDTO = RefundMarketPayOrderResponseDTO.builder()
                .userId(tradeRefundBehaviorEntity.getUserId())
                .orderId(tradeRefundBehaviorEntity.getOrderId())
                .teamId(tradeRefundBehaviorEntity.getTeamId())
                .code(tradeRefundBehaviorEntity.getTradeRefundBehaviorEnum().getCode())
                .info(tradeRefundBehaviorEntity.getTradeRefundBehaviorEnum().getInfo())
                .build();

            Response<RefundMarketPayOrderResponseDTO> response = Response.<RefundMarketPayOrderResponseDTO>builder()
                .code(ResponseCode.SUCCESS.getCode())
                .info(ResponseCode.SUCCESS.getInfo())
                .data(responseDTO)
                .build();

            log.info("营销拼团退单完成:{} outTradeNo:{} response:{}",
                requestDTO.getUserId(), requestDTO.getOutTradeNo(), JSON.toJSONString(response));
            return response;
        } catch (AppException e) {
            log.error("营销拼团退单业务异常:{} requestDTO:{}", requestDTO.getUserId(),
                JSON.toJSONString(requestDTO), e);
            return Response.<RefundMarketPayOrderResponseDTO>builder()
                .code(e.getCode())
                .info(e.getInfo())
                .build();
        } catch (Exception e) {
            log.error("营销拼团退单服务失败:{} requestDTO:{}", requestDTO.getUserId(),
                JSON.toJSONString(requestDTO), e);
            return Response.<RefundMarketPayOrderResponseDTO>builder()
                .code(ResponseCode.UN_ERROR.getCode())
                .info(ResponseCode.UN_ERROR.getInfo())
                .build();
        }
    }

}
