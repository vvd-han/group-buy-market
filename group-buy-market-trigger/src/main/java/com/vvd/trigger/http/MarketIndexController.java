package com.vvd.trigger.http;

import com.alibaba.fastjson.JSON;
import com.vvd.api.IMarketIndexService;
import com.vvd.api.dto.GoodsMarketRequestDTO;
import com.vvd.api.dto.GoodsMarketResponseDTO;
import com.vvd.api.response.Response;
import com.vvd.domain.activity.model.entity.MarketProductEntity;
import com.vvd.domain.activity.model.entity.TrialBalanceEntity;
import com.vvd.domain.activity.model.entity.UserGroupBuyOrderDetailEntity;
import com.vvd.domain.activity.model.valobj.GroupBuyActivityDiscountVO;
import com.vvd.domain.activity.model.valobj.TeamStatisticVO;
import com.vvd.domain.activity.service.IIndexGroupBuyMarketService;
import com.vvd.types.enums.ResponseCode;
import com.vvd.types.exception.AppException;
import com.vvd.types.annotations.RateLimiterAccessInterceptor;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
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
 * @description 拼团营销首页控制器（对外提供 C 端商品拼团聚合展示接口）
 * @create 2026/12/01 14:20
 */
@Slf4j
@RestController()
@CrossOrigin("*")
@RequestMapping("/api/v1/gbm/index/")
public class MarketIndexController implements IMarketIndexService {

    @Resource
    private IIndexGroupBuyMarketService indexGroupBuyMarketService;

    /**
     * 查询商品拼团营销配置：试算优惠价 -> 查进行中拼团(1个人+2随机) -> 查拼团热力统计 -> 聚合返回
     *
     * @param requestDTO 首页查询请求参数
     * @return 商品价格、可拼队伍列表与拼团统计
     */
    @RateLimiterAccessInterceptor(key = "userId", fallbackMethod = "queryGroupBuyMarketConfigFallBack", permitsPerSecond = 1.0d, blacklistCount = 1)
    @RequestMapping(value = "query_group_buy_market_config", method = RequestMethod.POST)
    @Override
    public Response<GoodsMarketResponseDTO> queryGroupBuyMarketConfig(
        @RequestBody GoodsMarketRequestDTO requestDTO) {
        try {
            if (null == requestDTO) {
                return Response.<GoodsMarketResponseDTO>builder()
                    .code(ResponseCode.ILLEGAL_PARAMETER.getCode())
                    .info(ResponseCode.ILLEGAL_PARAMETER.getInfo())
                    .build();
            }

            log.info("查询拼团营销配置开始:{} goodsId:{}", requestDTO.getUserId(), requestDTO.getGoodsId());

            if (StringUtils.isBlank(requestDTO.getUserId()) || StringUtils.isBlank(requestDTO.getSource())
                || StringUtils.isBlank(requestDTO.getChannel()) || StringUtils.isBlank(requestDTO.getGoodsId())) {
                return Response.<GoodsMarketResponseDTO>builder()
                    .code(ResponseCode.ILLEGAL_PARAMETER.getCode())
                    .info(ResponseCode.ILLEGAL_PARAMETER.getInfo())
                    .build();
            }

            // 1. 营销优惠试算（经过规则树完成 DCC 降级/切量、异步查库、人群可见判断与价格计算）
            TrialBalanceEntity trialBalanceEntity = indexGroupBuyMarketService.indexMarketTrial(
                MarketProductEntity.builder()
                    .userId(requestDTO.getUserId())
                    .source(requestDTO.getSource())
                    .channel(requestDTO.getChannel())
                    .goodsId(requestDTO.getGoodsId())
                    .build());

            // 兜底防护：用户对活动不可见或无有效活动配置时，直接返回无营销配置，防止后续空指针
            if (null == trialBalanceEntity || !Boolean.TRUE.equals(trialBalanceEntity.getIsVisible())
                || null == trialBalanceEntity.getGroupBuyActivityDiscountVO()) {
                return Response.<GoodsMarketResponseDTO>builder()
                    .code(ResponseCode.E0002.getCode())
                    .info(ResponseCode.E0002.getInfo())
                    .build();
            }

            GroupBuyActivityDiscountVO groupBuyActivityDiscountVO = trialBalanceEntity.getGroupBuyActivityDiscountVO();
            Long activityId = groupBuyActivityDiscountVO.getActivityId();

            // 2. 查询进行中拼团队伍（1 个个人拼团置顶 + 2 个他人随机进行中拼团）
            List<UserGroupBuyOrderDetailEntity> userGroupBuyOrderDetailEntities =
                indexGroupBuyMarketService.queryInProgressUserGroupBuyOrderDetailList(
                    activityId, requestDTO.getUserId(), 1, 2);

            // 3. 统计该活动的拼团热力数据
            TeamStatisticVO teamStatisticVO = indexGroupBuyMarketService.queryTeamStatisticByActivityId(activityId);

            // 4. 封装商品价格、拼团列表与统计数据
            GoodsMarketResponseDTO.Goods goods = GoodsMarketResponseDTO.Goods.builder()
                .goodsId(trialBalanceEntity.getGoodsId())
                .originalPrice(trialBalanceEntity.getOriginalPrice())
                .deductionPrice(trialBalanceEntity.getDeductionPrice())
                .payPrice(trialBalanceEntity.getPayPrice())
                .build();

            Date now = new Date();
            List<GoodsMarketResponseDTO.Team> teams = new ArrayList<>();
            if (null != userGroupBuyOrderDetailEntities && !userGroupBuyOrderDetailEntities.isEmpty()) {
                for (UserGroupBuyOrderDetailEntity detail : userGroupBuyOrderDetailEntities) {
                    teams.add(GoodsMarketResponseDTO.Team.builder()
                        .userId(detail.getUserId())
                        .teamId(detail.getTeamId())
                        .activityId(detail.getActivityId())
                        .targetCount(detail.getTargetCount())
                        .completeCount(detail.getCompleteCount())
                        .lockCount(detail.getLockCount())
                        .validStartTime(detail.getValidStartTime())
                        .validEndTime(detail.getValidEndTime())
                        .validTimeCountdown(
                            GoodsMarketResponseDTO.Team.differenceDateTime2Str(now, detail.getValidEndTime()))
                        .outTradeNo(detail.getOutTradeNo())
                        .build());
                }
            }

            GoodsMarketResponseDTO.TeamStatistic teamStatistic = GoodsMarketResponseDTO.TeamStatistic.builder()
                .allTeamCount(teamStatisticVO.getAllTeamCount())
                .allTeamCompleteCount(teamStatisticVO.getAllTeamCompleteCount())
                .allTeamUserCount(teamStatisticVO.getAllTeamUserCount())
                .build();

            Response<GoodsMarketResponseDTO> response = Response.<GoodsMarketResponseDTO>builder()
                .code(ResponseCode.SUCCESS.getCode())
                .info(ResponseCode.SUCCESS.getInfo())
                .data(GoodsMarketResponseDTO.builder()
                    .activityId(activityId)
                    .goods(goods)
                    .teamList(teams)
                    .teamStatistic(teamStatistic)
                    .build())
                .build();

            log.info("查询拼团营销配置完成:{} goodsId:{} response:{}",
                requestDTO.getUserId(), requestDTO.getGoodsId(), JSON.toJSONString(response));

            return response;
        } catch (AppException e) {
            log.error("查询拼团营销配置业务异常:{} goodsId:{}", requestDTO.getUserId(), requestDTO.getGoodsId(), e);
            return Response.<GoodsMarketResponseDTO>builder()
                .code(e.getCode())
                .info(e.getInfo())
                .build();
        } catch (Exception e) {
            log.error("查询拼团营销配置失败:{} goodsId:{}", requestDTO.getUserId(), requestDTO.getGoodsId(), e);
            return Response.<GoodsMarketResponseDTO>builder()
                .code(ResponseCode.UN_ERROR.getCode())
                .info(ResponseCode.UN_ERROR.getInfo())
                .build();
        }
    }

    /**
     * 拼团首页查询限流降级回调（由 RateLimiterAOP 在触发限流或黑名单时反射调用）
     *
     * @param requestDTO 首页查询请求参数
     * @return 0006 限流提示响应
     */
    public Response<GoodsMarketResponseDTO> queryGroupBuyMarketConfigFallBack(
        @RequestBody GoodsMarketRequestDTO requestDTO) {
        log.error("查询拼团营销配置限流:{}", null == requestDTO ? null : requestDTO.getUserId());
        return Response.<GoodsMarketResponseDTO>builder()
            .code(ResponseCode.RATE_LIMITER.getCode())
            .info(ResponseCode.RATE_LIMITER.getInfo())
            .build();
    }

}
