package com.vvd.infrastructure.dao;

import com.vvd.infrastructure.dao.po.GroupBuyOrder;
import java.util.List;
import java.util.Set;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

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

    /**
     * 按 teamId 集合批量查询处于拼单中、未满员且未过期的拼团主单（避免 N+1 循环查库）
     *
     * @param teamIds 拼团组队ID集合
     * @return 符合条件的拼团主单列表
     */
    List<GroupBuyOrder> queryGroupBuyProgressByTeamIds(@Param("teamIds") Set<String> teamIds);

    /**
     * 统计指定拼团集合的总开团数量
     *
     * @param teamIds 拼团组队ID集合
     * @return 总开团数
     */
    Integer queryAllTeamCount(@Param("teamIds") Set<String> teamIds);

    /**
     * 统计指定拼团集合中已成团完成的数量
     *
     * @param teamIds 拼团组队ID集合
     * @return 已成团数
     */
    Integer queryAllTeamCompleteCount(@Param("teamIds") Set<String> teamIds);

    /**
     * 统计指定拼团集合的累计参团总人次（求和 lock_count）
     *
     * @param teamIds 拼团组队ID集合
     * @return 累计参团人数
     */
    Integer queryAllUserCount(@Param("teamIds") Set<String> teamIds);

    /**
     * 退单更新主单-未支付未成团（lock_count 扣减，带 status = 0 与 lock_count > 0 乐观条件）
     *
     * @param groupBuyOrderReq 更新条件（需含 teamId、lockCount）
     * @return 更新影响行数
     */
    int unpaid2Refund(GroupBuyOrder groupBuyOrderReq);

    /**
     * 退单更新主单-已支付未成团（lock_count 与 complete_count 同步扣减）
     *
     * @param groupBuyOrderReq 更新条件（需含 teamId、lockCount、completeCount）
     * @return 更新影响行数
     */
    int paid2Refund(GroupBuyOrder groupBuyOrderReq);

    /**
     * 退单更新主单-已支付已成团且仍有剩余有效单（扣减进度并将状态置为 3-完成含退单）
     *
     * @param groupBuyOrderReq 更新条件（需含 teamId、lockCount、completeCount）
     * @return 更新影响行数
     */
    int paidTeam2Refund(GroupBuyOrder groupBuyOrderReq);

    /**
     * 退单更新主单-已支付已成团且为最后一笔有效单（扣减进度并将状态置为 2-失败）
     *
     * @param groupBuyOrderReq 更新条件（需含 teamId、lockCount、completeCount）
     * @return 更新影响行数
     */
    int paidTeam2RefundFail(GroupBuyOrder groupBuyOrderReq);

    /**
     * 按 teamId 集合批量查询拼团主单完整信息（不限有效期，供超时退单扫描聚合队伍信息）
     *
     * @param teamIds 拼单组队ID集合
     * @return 拼团主单列表
     */
    List<GroupBuyOrder> queryGroupBuyTeamByTeamIds(@Param("teamIds") Set<String> teamIds);

}
