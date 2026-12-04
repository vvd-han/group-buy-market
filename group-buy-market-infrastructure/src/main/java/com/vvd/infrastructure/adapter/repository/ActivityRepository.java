package com.vvd.infrastructure.adapter.repository;

import com.vvd.domain.activity.adapter.repository.IActivityRepository;
import com.vvd.domain.activity.model.entity.UserGroupBuyOrderDetailEntity;
import com.vvd.domain.activity.model.valobj.DiscountTypeEnum;
import com.vvd.domain.activity.model.valobj.GroupBuyActivityDiscountVO;
import com.vvd.domain.activity.model.valobj.SCSkuActivityVO;
import com.vvd.domain.activity.model.valobj.SkuVO;
import com.vvd.domain.activity.model.valobj.TeamStatisticVO;
import com.vvd.infrastructure.dao.ICrowdTagsDetailDao;
import com.vvd.infrastructure.dao.IGroupBuyActivityDao;
import com.vvd.infrastructure.dao.IGroupBuyDiscountDao;
import com.vvd.infrastructure.dao.IGroupBuyOrderDao;
import com.vvd.infrastructure.dao.IGroupBuyOrderListDao;
import com.vvd.infrastructure.dao.ISCSkuActivityDao;
import com.vvd.infrastructure.dao.ISkuDao;
import com.vvd.infrastructure.dao.po.GroupBuyActivity;
import com.vvd.infrastructure.dao.po.GroupBuyDiscount;
import com.vvd.infrastructure.dao.po.GroupBuyOrder;
import com.vvd.infrastructure.dao.po.GroupBuyOrderList;
import com.vvd.infrastructure.dao.po.SCSkuActivity;
import com.vvd.infrastructure.dao.po.Sku;
import com.vvd.infrastructure.dcc.DCCService;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import javax.annotation.Resource;
import org.springframework.stereotype.Repository;

/**
 * @author hanjiazhi
 * @description
 * @create 2026/11/11 15:59
 */
@Repository
public class ActivityRepository extends AbstractRepository implements IActivityRepository {

    @Resource
    private IGroupBuyActivityDao groupBuyActivityDao;

    @Resource
    private IGroupBuyDiscountDao groupBuyDiscountDao;

    @Resource
    private ISkuDao skuDao;

    @Resource
    private ISCSkuActivityDao skuActivityDao;

    @Resource
    private ICrowdTagsDetailDao crowdTagsDetailDao;

    @Resource
    private IGroupBuyOrderDao groupBuyOrderDao;

    @Resource
    private IGroupBuyOrderListDao groupBuyOrderListDao;


    @Override
    public GroupBuyActivityDiscountVO queryGroupBuyActivityDiscountVO(Long activityId) {
        // 优先从缓存获取并回写，关闭缓存开关时自动降级直连 DB
        GroupBuyActivity groupBuyActivityRes = getFromCacheOrDb(
            GroupBuyActivity.cacheRedisKey(activityId),
            () -> groupBuyActivityDao.queryValidGroupBuyActivityId(activityId));
        if (null == groupBuyActivityRes) {
            return null;
        }

        String discountId = groupBuyActivityRes.getDiscountId();

        // 优先从缓存获取折扣配置
        GroupBuyDiscount groupBuyDiscountRes = getFromCacheOrDb(
            GroupBuyDiscount.cacheRedisKey(discountId),
            () -> groupBuyDiscountDao.queryGroupBuyActivityDiscountByDiscountId(discountId));
        if (null == groupBuyDiscountRes) {
            return null;
        }

        GroupBuyActivityDiscountVO.GroupBuyDiscount groupBuyDiscount = GroupBuyActivityDiscountVO.GroupBuyDiscount.builder()
            .discountName(groupBuyDiscountRes.getDiscountName())
            .discountDesc(groupBuyDiscountRes.getDiscountDesc())
            .discountType(DiscountTypeEnum.get(groupBuyDiscountRes.getDiscountType()))
            .marketPlan(groupBuyDiscountRes.getMarketPlan())
            .marketExpr(groupBuyDiscountRes.getMarketExpr())
            .tagId(groupBuyDiscountRes.getTagId())
            .build();

        return GroupBuyActivityDiscountVO.builder()
            .activityId(groupBuyActivityRes.getActivityId())
            .activityName(groupBuyActivityRes.getActivityName())
            .groupBuyDiscount(groupBuyDiscount)
            .groupType(groupBuyActivityRes.getGroupType())
            .takeLimitCount(groupBuyActivityRes.getTakeLimitCount())
            .target(groupBuyActivityRes.getTarget())
            .validTime(groupBuyActivityRes.getValidTime())
            .status(groupBuyActivityRes.getStatus())
            .startTime(groupBuyActivityRes.getStartTime())
            .endTime(groupBuyActivityRes.getEndTime())
            .tagId(groupBuyActivityRes.getTagId())
            .tagScope(groupBuyActivityRes.getTagScope())
            .build();
    }

    @Override
    public SkuVO querySkuBySCGoodsId(String source, String channel, String goodsId) {
        Sku request = Sku.builder().source(source).channel(channel).goodsId(goodsId).build();
        Sku sku = skuDao.querySkuBySCGoodsId(request);
        if (null == sku) {
            return null;
        }
        return SkuVO.builder()
            .goodsId(sku.getGoodsId())
            .goodsName(sku.getGoodsName())
            .originalPrice(sku.getOriginalPrice())
            .build();
    }

    @Override
    public SCSkuActivityVO querySCSkuActivityBySCGoodsId(String source, String channel, String goodsId) {
        SCSkuActivity scSkuActivityReq = new SCSkuActivity();
        scSkuActivityReq.setSource(source);
        scSkuActivityReq.setChannel(channel);
        scSkuActivityReq.setGoodsId(goodsId);

        SCSkuActivity scSkuActivity = skuActivityDao.querySCSkuActivityBySCGoodsId(scSkuActivityReq);
        if (null == scSkuActivity) {
            return null;
        }

        return SCSkuActivityVO.builder()
            .source(scSkuActivity.getSource())
            .channel(scSkuActivity.getChannel())
            .activityId(scSkuActivity.getActivityId())
            .goodsId(scSkuActivity.getGoodsId())
            .build();
    }

    @Override
    public boolean isTagCrowdRange(String tagId, String userId) {
        return crowdTagsDetailDao.containsUser(tagId, userId);
    }

    @Override
    public boolean downgradeSwitch() {
        return dccService.isDowngradeSwitch();
    }

    @Override
    public boolean cutRange(String userId) {
        return dccService.isCutRange(userId);
    }

    /**
     * 查询当前用户自己进行中的拼团队伍明细
     */
    @Override
    public List<UserGroupBuyOrderDetailEntity> queryInProgressUserGroupBuyOrderDetailListByOwner(
        Long activityId, String userId, Integer ownerCount) {
        GroupBuyOrderList req = new GroupBuyOrderList();
        req.setActivityId(activityId);
        req.setUserId(userId);
        req.setCount(ownerCount);

        List<GroupBuyOrderList> orderLists =
            groupBuyOrderListDao.queryInProgressUserGroupBuyOrderDetailListByUserId(req);
        return buildUserGroupBuyOrderDetailList(orderLists);
    }

    /**
     * 随机查询其他用户进行中的拼团队伍明细（多捞2倍候选池、按 teamId 去重后随机洗牌截取）
     */
    @Override
    public List<UserGroupBuyOrderDetailEntity> queryInProgressUserGroupBuyOrderDetailListByRandom(
        Long activityId, String userId, Integer randomCount) {
        GroupBuyOrderList req = new GroupBuyOrderList();
        req.setActivityId(activityId);
        req.setUserId(userId);
        // 放大 2 倍候选池以便洗牌随机推荐
        req.setCount(randomCount * 2);

        List<GroupBuyOrderList> orderLists =
            groupBuyOrderListDao.queryInProgressUserGroupBuyOrderDetailListByRandom(req);
        if (null == orderLists || orderLists.isEmpty()) {
            return Collections.emptyList();
        }

        // 按 teamId 去重，避免同一个拼团里有多个成员时在首页展示重复卡片
        Map<String, GroupBuyOrderList> distinctByTeam = new LinkedHashMap<>();
        for (GroupBuyOrderList item : orderLists) {
            if (null != item.getTeamId() && !item.getTeamId().isEmpty()) {
                distinctByTeam.putIfAbsent(item.getTeamId(), item);
            }
        }
        List<GroupBuyOrderList> uniqueList = new ArrayList<>(distinctByTeam.values());

        if (uniqueList.size() > randomCount) {
            Collections.shuffle(uniqueList);
            uniqueList = uniqueList.subList(0, randomCount);
        }

        return buildUserGroupBuyOrderDetailList(uniqueList);
    }

    /**
     * 统计指定活动的开团数、已成团数和累计参团总人次
     */
    @Override
    public TeamStatisticVO queryTeamStatisticByActivityId(Long activityId) {
        List<String> teamIdList =
            groupBuyOrderListDao.queryInProgressUserGroupBuyOrderTeamIdsByActivityId(activityId);
        if (null == teamIdList || teamIdList.isEmpty()) {
            return TeamStatisticVO.builder()
                .allTeamCount(0)
                .allTeamCompleteCount(0)
                .allTeamUserCount(0)
                .build();
        }

        Set<String> teamIds = teamIdList.stream()
            .filter(id -> null != id && !id.isEmpty())
            .collect(Collectors.toSet());
        if (teamIds.isEmpty()) {
            return TeamStatisticVO.builder()
                .allTeamCount(0)
                .allTeamCompleteCount(0)
                .allTeamUserCount(0)
                .build();
        }

        Integer allTeamCount = groupBuyOrderDao.queryAllTeamCount(teamIds);
        Integer allTeamCompleteCount = groupBuyOrderDao.queryAllTeamCompleteCount(teamIds);
        Integer allTeamUserCount = groupBuyOrderDao.queryAllUserCount(teamIds);

        return TeamStatisticVO.builder()
            .allTeamCount(null != allTeamCount ? allTeamCount : 0)
            .allTeamCompleteCount(null != allTeamCompleteCount ? allTeamCompleteCount : 0)
            .allTeamUserCount(null != allTeamUserCount ? allTeamUserCount : 0)
            .build();
    }

    /**
     * 批量按 teamIds 反查拼团主单并拼装明细实体，避免在循环中逐条查库（N+1 问题）
     */
    private List<UserGroupBuyOrderDetailEntity> buildUserGroupBuyOrderDetailList(
        List<GroupBuyOrderList> orderLists) {
        if (null == orderLists || orderLists.isEmpty()) {
            return Collections.emptyList();
        }

        Set<String> teamIds = orderLists.stream()
            .map(GroupBuyOrderList::getTeamId)
            .filter(teamId -> null != teamId && !teamId.isEmpty())
            .collect(Collectors.toSet());
        if (teamIds.isEmpty()) {
            return Collections.emptyList();
        }

        List<GroupBuyOrder> groupBuyOrders = groupBuyOrderDao.queryGroupBuyProgressByTeamIds(teamIds);
        if (null == groupBuyOrders || groupBuyOrders.isEmpty()) {
            return Collections.emptyList();
        }

        Map<String, GroupBuyOrder> groupBuyOrderMap = groupBuyOrders.stream()
            .collect(Collectors.toMap(GroupBuyOrder::getTeamId, order -> order, (a, b) -> a));

        List<UserGroupBuyOrderDetailEntity> result = new ArrayList<>();
        for (GroupBuyOrderList item : orderLists) {
            GroupBuyOrder groupBuyOrder = groupBuyOrderMap.get(item.getTeamId());
            if (null == groupBuyOrder) {
                continue;
            }
            result.add(UserGroupBuyOrderDetailEntity.builder()
                .userId(item.getUserId())
                .teamId(groupBuyOrder.getTeamId())
                .activityId(groupBuyOrder.getActivityId())
                .targetCount(groupBuyOrder.getTargetCount())
                .completeCount(groupBuyOrder.getCompleteCount())
                .lockCount(groupBuyOrder.getLockCount())
                .validStartTime(groupBuyOrder.getValidStartTime())
                .validEndTime(groupBuyOrder.getValidEndTime())
                .outTradeNo(item.getOutTradeNo())
                .build());
        }
        return result;
    }

}
