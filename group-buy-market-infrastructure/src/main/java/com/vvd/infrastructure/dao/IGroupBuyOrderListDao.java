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

}
