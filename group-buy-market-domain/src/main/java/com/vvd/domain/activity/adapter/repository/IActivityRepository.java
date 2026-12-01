package com.vvd.domain.activity.adapter.repository;

import com.vvd.domain.activity.model.entity.UserGroupBuyOrderDetailEntity;
import com.vvd.domain.activity.model.valobj.GroupBuyActivityDiscountVO;
import com.vvd.domain.activity.model.valobj.SCSkuActivityVO;
import com.vvd.domain.activity.model.valobj.SkuVO;
import com.vvd.domain.activity.model.valobj.TeamStatisticVO;
import java.util.List;

public interface IActivityRepository {

    GroupBuyActivityDiscountVO queryGroupBuyActivityDiscountVO(Long activityId);

    SkuVO querySkuBySCGoodsId(String source, String channel, String goodsId);

    SCSkuActivityVO querySCSkuActivityBySCGoodsId(String source, String channel, String goodsId);

    boolean isTagCrowdRange(String tagId, String userId);

    boolean downgradeSwitch();

    boolean cutRange(String userId);

    /**
     * 查询当前用户自己发起或参与的进行中拼团队伍（用于首页置顶展示）
     *
     * @param activityId 活动ID
     * @param userId     当前用户ID
     * @param ownerCount 最多查询条数
     * @return 个人进行中拼团列表
     */
    List<UserGroupBuyOrderDetailEntity> queryInProgressUserGroupBuyOrderDetailListByOwner(
        Long activityId, String userId, Integer ownerCount);

    /**
     * 随机查询其他用户发起的进行中且未满员拼团队伍（供当前用户一键“去拼单”）
     *
     * @param activityId  活动ID
     * @param userId      当前用户ID（排除自己）
     * @param randomCount 最多展示条数
     * @return 他人随机进行中拼团列表
     */
    List<UserGroupBuyOrderDetailEntity> queryInProgressUserGroupBuyOrderDetailListByRandom(
        Long activityId, String userId, Integer randomCount);

    /**
     * 按活动ID统计拼团总体数据（开团数、成团数、参团总人次）
     *
     * @param activityId 活动ID
     * @return 拼团统计值对象
     */
    TeamStatisticVO queryTeamStatisticByActivityId(Long activityId);

}
