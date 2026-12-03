package com.vvd.domain.trade.service.lock.factory;

import com.vvd.domain.trade.model.entity.GroupBuyActivityEntity;
import com.vvd.domain.trade.model.entity.TradeLockRuleCommandEntity;
import com.vvd.domain.trade.model.entity.TradeLockRuleFilterBackEntity;
import com.vvd.domain.trade.service.lock.filter.ActivityUsabilityRuleFilter;
import com.vvd.domain.trade.service.lock.filter.UserTakeLimitRuleFilter;
import com.vvd.types.design.framework.link.model2.LinkArmory;
import com.vvd.types.design.framework.link.model2.chain.BusinessLinkedList;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Service;

/**
 * @author hanjiazhi
 * @description 交易锁单规则过滤工厂（负责装配锁单责任链及定义节点共享上下文）
 * @create 2026/11/27 20:21
 */
@Slf4j
@Service
public class TradeLockRuleFilterFactory {

    private static final String teamStockKey = "group_buy_market_team_stock_key_";

    /**
     * 装配锁单规则责任链并注册为 Spring Bean 执行顺序：1. 活动可用性校验 -> 2. 用户参与次数限制校验
     *
     * @param activityUsabilityRuleFilter 活动可用性规则过滤节点
     * @param userTakeLimitRuleFilter     用户限购次数规则过滤节点
     * @return 装配好的业务责任链对象
     */
    @Bean("tradeRuleFilter")
    public BusinessLinkedList<TradeLockRuleCommandEntity, TradeLockRuleFilterFactory.DynamicContext, TradeLockRuleFilterBackEntity> tradeRuleFilter(
        ActivityUsabilityRuleFilter activityUsabilityRuleFilter,
        UserTakeLimitRuleFilter userTakeLimitRuleFilter) {
        // 按业务校验顺序串联节点：先确认活动有效，再校验用户限购，避免对无效活动多做一次用户统计查询
        LinkArmory<TradeLockRuleCommandEntity, TradeLockRuleFilterFactory.DynamicContext, TradeLockRuleFilterBackEntity> linkArmory =
            new LinkArmory<>("交易规则过滤链", activityUsabilityRuleFilter, userTakeLimitRuleFilter);

        return linkArmory.getLogicLink();
    }

    /**
     * 生成拼团队伍锁单占坑 Redis Key
     *
     * @param activityId 活动ID
     * @param teamId     拼单组队ID
     * @return 锁单计数 Key
     */
    public static String generateTeamStockKey(Long activityId, String teamId) {
        return teamStockKey + activityId + "_" + teamId;
    }

    /**
     * 生成拼团队伍退单恢复额度的 Redis Key（退单成功后 +1，占坑扣减时用于补偿额度）
     *
     * @param activityId 活动ID
     * @param teamId     拼单组队ID
     * @return 恢复计数 Key
     */
    public static String generateRecoveryTeamStockKey(Long activityId, String teamId) {
        return teamStockKey + activityId + "_" + teamId + "_recovery";
    }


    /**
     * @author hanjiazhi
     * @description 锁单责任链动态上下文（在同一次请求的不同过滤节点之间共享数据）
     * @create 2026/11/27 20:21
     */
    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class DynamicContext {

        /**
         * 拼团活动信息（由节点1查库后写入，供后续节点直接读取，避免重复查库）
         */
        private GroupBuyActivityEntity groupBuyActivity;

    }

}
