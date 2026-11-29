package com.vvd.infrastructure.dao;

import com.vvd.infrastructure.dao.po.GroupBuyOrder;
import org.apache.ibatis.annotations.Mapper;

/**
 * @author hanjiazhi
 * @description
 * @create 2026/11/25 20:57
 */
@Mapper
public interface IGroupBuyOrderDao {

    void insert(GroupBuyOrder groupBuyOrder);

    int updateAddLockCount(String teamId);

    int updateSubtractionLockCount(String teamId);

    GroupBuyOrder queryGroupBuyProgress(String teamId);

    /**
     * 根据拼团组队ID查询拼团主单完整信息（含有效时间窗与回调配置）
     *
     * @param teamId 拼单组队ID
     * @return 拼团主单持久化对象
     */
    GroupBuyOrder queryGroupBuyTeamByTeamId(String teamId);

    /**
     * 累加拼团已完成支付人数（仅在 complete_count < target_count 时生效，防并发超加）
     *
     * @param teamId 拼单组队ID
     * @return 更新影响行数
     */
    int updateAddCompleteCount(String teamId);

    /**
     * 将拼团主单状态推进为“完成”（仅在原状态为 0-拼单中 时更新，防并发重复成团）
     *
     * @param teamId 拼单组队ID
     * @return 更新影响行数
     */
    int updateOrderStatus2COMPLETE(String teamId);

}
