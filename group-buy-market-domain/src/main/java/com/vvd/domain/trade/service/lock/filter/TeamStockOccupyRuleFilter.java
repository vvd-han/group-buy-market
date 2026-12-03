package com.vvd.domain.trade.service.lock.filter;

import com.vvd.domain.trade.adapter.repository.ITradeRepository;
import com.vvd.domain.trade.model.entity.GroupBuyActivityEntity;
import com.vvd.domain.trade.model.entity.TradeLockRuleCommandEntity;
import com.vvd.domain.trade.model.entity.TradeLockRuleFilterBackEntity;
import com.vvd.domain.trade.service.lock.factory.TradeLockRuleFilterFactory;
import com.vvd.types.design.framework.link.model2.handler.ILogicHandler;
import com.vvd.types.enums.ResponseCode;
import com.vvd.types.exception.AppException;
import javax.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

/**
 * @author hanjiazhi
 * @description 组队库存占用规则过滤节点（参团前在 Redis 无锁原子占坑，拦截超量并发流量）
 * @create 2026/12/03 16:42
 */
@Slf4j
@Service
public class TeamStockOccupyRuleFilter implements
    ILogicHandler<TradeLockRuleCommandEntity, TradeLockRuleFilterFactory.DynamicContext, TradeLockRuleFilterBackEntity> {

    @Resource
    private ITradeRepository repository;

    /**
     * 校验并抢占拼团队伍 Redis 缓存名额；首次开团直接放行，参团超限时抛 E0107 拦截
     *
     * @param requestParameter 锁单规则命令入参
     * @param dynamicContext   责任链共享上下文
     * @return 锁单规则过滤结果（携带用户已参与次数及参团恢复 Key）
     */
    @Override
    public TradeLockRuleFilterBackEntity apply(TradeLockRuleCommandEntity requestParameter,
        TradeLockRuleFilterFactory.DynamicContext dynamicContext) throws Exception {
        log.info("交易规则过滤-组队库存校验 userId:{} activityId:{} teamId:{}",
            requestParameter.getUserId(), requestParameter.getActivityId(), requestParameter.getTeamId());

        // 1. teamId 为空表示首次开团，团长自带第 1 个名额，无需抢占已有队伍缓存库存
        String teamId = requestParameter.getTeamId();
        if (StringUtils.isBlank(teamId)) {
            return TradeLockRuleFilterBackEntity.builder()
                .userTakeOrderCount(dynamicContext.getUserTakeOrderCount())
                .build();
        }

        // 2. 参团请求前置抢占 Redis 缓存名额，将超量流量挡在数据库之外
        GroupBuyActivityEntity groupBuyActivity = dynamicContext.getGroupBuyActivity();
        Integer target = groupBuyActivity.getTarget();
        Integer validTime = groupBuyActivity.getValidTime();
        String teamStockKey = dynamicContext.generateTeamStockKey(teamId);
        String recoveryTeamStockKey = dynamicContext.generateRecoveryTeamStockKey(teamId);

        boolean status = repository.occupyTeamStock(teamStockKey, recoveryTeamStockKey, target, validTime);
        if (!status) {
            log.warn("交易规则过滤-组队库存校验抢占失败 userId:{} activityId:{} teamStockKey:{}",
                requestParameter.getUserId(), requestParameter.getActivityId(), teamStockKey);
            throw new AppException(ResponseCode.E0107);
        }

        // 3. 占坑成功，返回恢复 Key 供后续落库异常时补偿回补
        return TradeLockRuleFilterBackEntity.builder()
            .userTakeOrderCount(dynamicContext.getUserTakeOrderCount())
            .recoveryTeamStockKey(recoveryTeamStockKey)
            .build();
    }

}
