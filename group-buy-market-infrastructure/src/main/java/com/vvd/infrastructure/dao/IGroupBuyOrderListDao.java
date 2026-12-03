package com.vvd.infrastructure.dao;

import com.vvd.infrastructure.dao.po.GroupBuyOrderList;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;

/**
 * @author hanjiazhi
 * @description
 * @create 2026/11/25 20:58
 */
@Mapper
public interface IGroupBuyOrderListDao {

    void insert(GroupBuyOrderList groupBuyOrderListReq);

    GroupBuyOrderList queryGroupBuyOrderRecordByOutTradeNo(GroupBuyOrderList groupBuyOrderListReq);

    /**
     * 统计指定用户在某拼团活动下的历史参与订单数（命中联合索引 idx_user_id_activity_id）
     *
     * @param groupBuyOrderListReq 查询条件（需填充 userId、activityId）
     * @return 用户已参与次数
     */
    Integer queryOrderCountByActivityId(GroupBuyOrderList groupBuyOrderListReq);

    /**
     * 将用户锁单明细更新为“消费完成”并记录支付时间（带 status = 0 乐观条件防重复结算）
     *
     * @param groupBuyOrderListReq 更新条件（需含 userId、outTradeNo、outTradeTime）
     * @return 更新影响行数
     */
    int updateOrderStatus2COMPLETE(GroupBuyOrderList groupBuyOrderListReq);

    /**
     * 查询指定拼团队伍下所有已消费完成的外部交易单号列表（用于成团回调参数组装）
     *
     * @param teamId 拼单组队ID
     * @return 已完成的外部交易单号集合
     */
    List<String> queryGroupBuyCompleteOrderOutTradeNoListByTeamId(String teamId);

    /**
     * 查询指定用户在某活动下进行中的拼单记录（用于首页个人置顶展示）
     *
     * @param groupBuyOrderListReq 查询条件（需含 activityId、userId、count）
     * @return 个人进行中拼单明细列表
     */
    List<GroupBuyOrderList> queryInProgressUserGroupBuyOrderDetailListByUserId(
        GroupBuyOrderList groupBuyOrderListReq);

    /**
     * 查询其他用户在某活动下进行中的拼单记录候选集（用于首页随机“去拼单”推荐）
     *
     * @param groupBuyOrderListReq 查询条件（需含 activityId、userId、count）
     * @return 他人进行中拼单明细候选列表
     */
    List<GroupBuyOrderList> queryInProgressUserGroupBuyOrderDetailListByRandom(
        GroupBuyOrderList groupBuyOrderListReq);

    /**
     * 查询某活动下所有产生过有效拼单的去重 team_id 列表（用于拼团统计，兼容 MySQL 8 ONLY_FULL_GROUP_BY）
     *
     * @param activityId 活动ID
     * @return 去重后的拼团组队ID列表
     */
    List<String> queryInProgressUserGroupBuyOrderTeamIdsByActivityId(Long activityId);

    /**
     * 按用户ID和外部交易单号查询拼单明细（不限 status，专供退单流程覆盖未支付/已支付/已退单全状态）
     *
     * @param groupBuyOrderListReq 查询条件（需含 userId、outTradeNo）
     * @return 拼单明细持久化对象
     */
    GroupBuyOrderList queryGroupBuyOrderRecordByOutTradeNoForRefund(GroupBuyOrderList groupBuyOrderListReq);

    /**
     * 退单关闭明细-未支付未成团（status: 0 -> 2）
     *
     * @param groupBuyOrderListReq 更新条件（需含 userId、orderId）
     * @return 更新影响行数
     */
    int unpaid2Refund(GroupBuyOrderList groupBuyOrderListReq);

    /**
     * 退单关闭明细-已支付未成团（status: 1 -> 2）
     *
     * @param groupBuyOrderListReq 更新条件（需含 userId、orderId）
     * @return 更新影响行数
     */
    int paid2Refund(GroupBuyOrderList groupBuyOrderListReq);

    /**
     * 退单关闭明细-已支付已成团（status: 1 -> 2）
     *
     * @param groupBuyOrderListReq 更新条件（需含 userId、orderId）
     * @return 更新影响行数
     */
    int paidTeam2Refund(GroupBuyOrderList groupBuyOrderListReq);

    /**
     * 查询超时未支付的拼单明细列表（明细未支付、拼团进行中且活动或拼团有效窗已过期，单批上限 10 条）
     *
     * @return 超时未支付拼单明细列表
     */
    List<GroupBuyOrderList> queryTimeoutUnpaidOrderList();

}
