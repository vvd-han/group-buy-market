package com.vvd.domain.trade.adapter.repository;

import com.vvd.domain.activity.model.entity.UserGroupBuyOrderDetailEntity;
import com.vvd.domain.trade.model.aggregate.GroupBuyOrderAggregate;
import com.vvd.domain.trade.model.aggregate.GroupBuyRefundAggregate;
import com.vvd.domain.trade.model.aggregate.GroupBuyTeamSettlementAggregate;
import com.vvd.domain.trade.model.entity.GroupBuyActivityEntity;
import com.vvd.domain.trade.model.entity.GroupBuyTeamEntity;
import com.vvd.domain.trade.model.entity.MarketPayOrderEntity;
import com.vvd.domain.trade.model.entity.NotifyTaskEntity;
import com.vvd.domain.trade.model.valobj.GroupBuyProgressVO;
import java.util.List;

/**
 * @author hanjiazhi
 * @description 拼团交易仓储服务接口（由基础设施层实现具体的数据存取）
 * @create 2026/11/26 21:19
 */
public interface ITradeRepository {

    /**
     * 根据用户ID和外部交易单号查询未支付的营销预购订单（用于锁单幂等校验）
     *
     * @param userId     用户ID
     * @param outTradeNo 外部唯一交易单号
     * @return 未支付的营销预购订单实体，不存在则返回 null
     */
    MarketPayOrderEntity queryMarketPayOrderEntityByOutTradeNo(String userId, String outTradeNo);

    /**
     * 锁定拼团营销预支付订单（开团新建主单或参团累加锁单数，并写入用户拼单明细）
     *
     * @param groupBuyOrderAggregate 拼团订单聚合对象
     * @return 锁单成功后的营销预购订单实体
     */
    MarketPayOrderEntity lockMarketPayOrder(GroupBuyOrderAggregate groupBuyOrderAggregate);

    /**
     * 查询指定拼团队伍的当前进度（目标人数、完成人数、锁单人数）
     *
     * @param teamId 拼单组队ID
     * @return 拼团进度值对象
     */
    GroupBuyProgressVO queryGroupBuyProgress(String teamId);

    /**
     * 根据活动ID查询拼团活动配置实体（供锁单规则链校验活动状态与有效期）
     *
     * @param activityId 活动ID
     * @return 拼团活动实体，不存在则返回 null
     */
    GroupBuyActivityEntity queryGroupBuyActivityEntityByActivityId(Long activityId);

    /**
     * 查询指定用户在某个拼团活动下已参与的订单次数（用于单用户限购校验）
     *
     * @param activityId 活动ID
     * @param userId     用户ID
     * @return 用户已参与次数
     */
    Integer queryOrderCountByActivityId(Long activityId, String userId);

    /**
     * 根据拼团组队ID查询拼团主单实体（供结算规则链校验有效时间窗与成团进度）
     *
     * @param teamId 拼单组队ID
     * @return 拼团组队实体，查无记录时返回 null
     */
    GroupBuyTeamEntity queryGroupBuyTeamByTeamId(String teamId);

    /**
     * 原子执行拼团交易结算（更新明细完成状态、累加完成人数；满员时更新主单完成并写入本地回调任务表）
     *
     * @param groupBuyTeamSettlementAggregate 拼团结算聚合对象
     * @return true 表示本次结算刚好触发满员成团，false 表示拼团仍在进行中
     */
    boolean settlementMarketPayOrder(GroupBuyTeamSettlementAggregate groupBuyTeamSettlementAggregate);

    /**
     * 判断渠道来源（source + channel）是否命中 DCC 动态黑名单
     *
     * @param source  渠道
     * @param channel 来源
     * @return true 表示命中黑名单需要拦截，false 表示放行
     */
    boolean isSCBlackIntercept(String source, String channel);

    /**
     * 查询所有未执行完成的回调任务列表（status 为 0-初始 或 2-重试，供定时补偿 Job 扫描）
     *
     * @return 未完成回调任务列表
     */
    List<NotifyTaskEntity> queryUnExecutedNotifyTaskList();

    /**
     * 查询指定拼团队伍下未执行完成的回调任务列表（供成团后实时触发回调）
     *
     * @param teamId 拼单组队ID
     * @return 未完成回调任务列表
     */
    List<NotifyTaskEntity> queryUnExecutedNotifyTaskList(String teamId);

    /**
     * 更新回调任务状态为“完成”（notify_status = 1，同时 notify_count + 1）
     *
     * @param notifyTaskEntity 回调任务实体
     * @return 更新影响行数
     */
    int updateNotifyTaskStatusSuccess(NotifyTaskEntity notifyTaskEntity);

    /**
     * 更新回调任务状态为“失败”（重试达上限后标记为终态 notify_status = 3）
     *
     * @param notifyTaskEntity 回调任务实体
     * @return 更新影响行数
     */
    int updateNotifyTaskStatusError(NotifyTaskEntity notifyTaskEntity);

    /**
     * 更新回调任务状态为“重试”（notify_status = 2，notify_count + 1，等待下次定时任务补偿）
     *
     * @param notifyTaskEntity 回调任务实体
     * @return 更新影响行数
     */
    int updateNotifyTaskStatusRetry(NotifyTaskEntity notifyTaskEntity);

    /**
     * 按用户ID和外部交易单号查询拼单明细（不限订单状态，供退单责任链查询 CREATE/COMPLETE/CLOSE 全状态记录）
     *
     * @param userId     用户ID
     * @param outTradeNo 外部唯一交易单号
     * @return 拼单预购订单实体，不存在则返回 null
     */
    MarketPayOrderEntity queryMarketPayOrderEntityByOutTradeNoForRefund(String userId, String outTradeNo);

    /**
     * 退单落库-未支付且未成团（明细置 CLOSE，主单 lock_count - 1，并写入退单 MQ 本地通知任务）
     *
     * @param groupBuyRefundAggregate 拼团退单聚合根
     * @return 落库后的退单通知任务实体
     */
    NotifyTaskEntity unpaid2Refund(GroupBuyRefundAggregate groupBuyRefundAggregate);

    /**
     * 退单落库-已支付且未成团（明细置 CLOSE，主单 lock_count - 1 且 complete_count - 1，并写入退单 MQ 本地通知任务）
     *
     * @param groupBuyRefundAggregate 拼团退单聚合根
     * @return 落库后的退单通知任务实体
     */
    NotifyTaskEntity paid2Refund(GroupBuyRefundAggregate groupBuyRefundAggregate);

    /**
     * 退单落库-已支付且已成团（明细置 CLOSE，主单扣减进度并更新为 FAIL 或 COMPLETE_FAIL，并写入退单 MQ 本地通知任务）
     *
     * @param groupBuyRefundAggregate 拼团退单聚合根
     * @return 落库后的退单通知任务实体
     */
    NotifyTaskEntity paidTeam2Refund(GroupBuyRefundAggregate groupBuyRefundAggregate);

    /**
     * 退单成功后按 orderId 防重，累加拼团队伍的 Redis 锁单恢复计数
     *
     * @param recoveryTeamStockKey 队伍恢复额度 Redis Key
     * @param orderId              预购订单ID（用于防重锁）
     */
    void refund2AddRecovery(String recoveryTeamStockKey, String orderId);

    /**
     * 查询已超时且未支付的拼单明细列表（每次最多返回 10 条，供定时退单 Job 消费）
     *
     * @return 超时未支付拼单明细列表
     */
    List<UserGroupBuyOrderDetailEntity> queryTimeoutUnpaidOrderList();

    /**
     * 抢占拼团队伍 Redis 缓存库存名额（无锁 incr + 恢复量补偿 + 槽位 setNx 兜底）
     *
     * @param teamStockKey         队伍锁单占坑计数 Key
     * @param recoveryTeamStockKey 队伍失败/退单恢复计数 Key
     * @param target               拼团目标成团人数
     * @param validTime            拼团有效时长（分钟）
     * @return true 表示占坑成功可进入落库，false 表示缓存名额已满
     */
    boolean occupyTeamStock(String teamStockKey, String recoveryTeamStockKey, Integer target, Integer validTime);

    /**
     * 落库失败时回补拼团队伍 Redis 缓存恢复量（recoveryTeamStockKey + 1）
     *
     * @param recoveryTeamStockKey 队伍恢复计数 Key（开团场景为空，直接忽略）
     * @param validTime            拼团有效时长（分钟）
     */
    void recoveryTeamStock(String recoveryTeamStockKey, Integer validTime);

}
