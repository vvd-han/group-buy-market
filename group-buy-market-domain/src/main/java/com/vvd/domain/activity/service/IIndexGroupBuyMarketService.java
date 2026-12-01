package com.vvd.domain.activity.service;

import com.vvd.domain.activity.model.entity.MarketProductEntity;
import com.vvd.domain.activity.model.entity.TrialBalanceEntity;
import com.vvd.domain.activity.model.entity.UserGroupBuyOrderDetailEntity;
import com.vvd.domain.activity.model.valobj.TeamStatisticVO;
import java.util.List;

/**
 * @author hanjiazhi
 * @description
 * @create 2026/11/3 17:27
 */
public interface IIndexGroupBuyMarketService {

    TrialBalanceEntity indexMarketTrial(MarketProductEntity marketProductEntity) throws Exception;

    /**
     * 查询首页展示的进行中拼团队伍列表（个人拼团置顶 + 他人拼团随机推荐）
     *
     * @param activityId  活动ID
     * @param userId      当前用户ID
     * @param ownerCount  个人拼团展示条数（通常为 1）
     * @param randomCount 他人随机拼团展示条数（通常为 2）
     * @return 合并后的拼团队伍明细列表
     */
    List<UserGroupBuyOrderDetailEntity> queryInProgressUserGroupBuyOrderDetailList(
        Long activityId, String userId, Integer ownerCount, Integer randomCount);

    /**
     * 查询指定活动的拼团热力统计数据
     *
     * @param activityId 活动ID
     * @return 拼团统计值对象
     */
    TeamStatisticVO queryTeamStatisticByActivityId(Long activityId);

}
