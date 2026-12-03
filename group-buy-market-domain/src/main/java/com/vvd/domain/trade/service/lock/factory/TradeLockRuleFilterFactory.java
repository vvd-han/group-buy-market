package com.vvd.domain.trade.service.lock.factory;

import com.vvd.domain.trade.model.entity.GroupBuyActivityEntity;
import com.vvd.domain.trade.model.entity.TradeLockRuleCommandEntity;
import com.vvd.domain.trade.model.entity.TradeLockRuleFilterBackEntity;
import com.vvd.domain.trade.service.lock.filter.ActivityUsabilityRuleFilter;
import com.vvd.domain.trade.service.lock.filter.TeamStockOccupyRuleFilter;
import com.vvd.domain.trade.service.lock.filter.UserTakeLimitRuleFilter;
import com.vvd.types.design.framework.link.model2.LinkArmory;
import com.vvd.types.design.framework.link.model2.chain.BusinessLinkedList;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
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
     * 装配锁单规则责任链并注册为 Spring Bean 执行顺序：1. 活动可用性校验 -> 2. 用户参与次数限制校验 -> 3. 拼团队伍缓存库存占坑校验
     */
    @Bean("tradeRuleFilter")
    public BusinessLinkedList<TradeLockRuleCommandEntity, TradeLockRuleFilterFactory.DynamicContext, TradeLockRuleFilterBackEntity> tradeRuleFilter(
        ActivityUsabilityRuleFilter activityUsabilityRuleFilter,
        UserTakeLimitRuleFilter userTakeLimitRuleFilter,
        TeamStockOccupyRuleFilter teamStockOccupyRuleFilter) {
        // 先校验静态规则与用户限购，最后才执行有副作用的 Redis 占坑，避免无效请求白白占用库存
        LinkArmory<TradeLockRuleCommandEntity, TradeLockRuleFilterFactory.DynamicContext, TradeLockRuleFilterBackEntity> linkArmory =
            new LinkArmory<>("交易规则过滤链",
                activityUsabilityRuleFilter,
                userTakeLimitRuleFilter,
                teamStockOccupyRuleFilter);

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

        /**
         * 用户在当前活动下已参与次数（由节点2写入，供链尾节点组装返回值）
         */
        private Integer userTakeOrderCount;

        /**
         * 基于当前活动上下文生成拼团队伍占坑 Redis Key
         */
        public String generateTeamStockKey(String teamId) {
            if (StringUtils.isBlank(teamId)) {
                return null;
            }
            return TradeLockRuleFilterFactory.generateTeamStockKey(groupBuyActivity.getActivityId(), teamId);
        }

        /**
         * 基于当前活动上下文生成拼团队伍恢复量 Redis Key
         */
        public String generateRecoveryTeamStockKey(String teamId) {
            if (StringUtils.isBlank(teamId)) {
                return null;
            }
            return TradeLockRuleFilterFactory.generateRecoveryTeamStockKey(groupBuyActivity.getActivityId(), teamId);
        }

    }

}
