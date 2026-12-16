package com.vvd.infrastructure.adapter.repository;

import com.alibaba.fastjson.JSON;
import com.vvd.domain.trade.adapter.repository.ITradeRepository;
import com.vvd.domain.trade.model.aggregate.GroupBuyOrderAggregate;
import com.vvd.domain.trade.model.aggregate.GroupBuyTeamSettlementAggregate;
import com.vvd.domain.trade.model.entity.GroupBuyActivityEntity;
import com.vvd.domain.trade.model.entity.GroupBuyTeamEntity;
import com.vvd.domain.trade.model.entity.MarketPayOrderEntity;
import com.vvd.domain.trade.model.entity.NotifyTaskEntity;
import com.vvd.domain.trade.model.entity.PayActivityEntity;
import com.vvd.domain.trade.model.entity.PayDiscountEntity;
import com.vvd.domain.trade.model.entity.TradePaySuccessEntity;
import com.vvd.domain.trade.model.entity.UserEntity;
import com.vvd.domain.trade.model.valobj.GroupBuyProgressVO;
import com.vvd.domain.trade.model.valobj.TradeOrderStatusEnumVO;
import com.vvd.infrastructure.dao.IGroupBuyActivityDao;
import com.vvd.infrastructure.dao.IGroupBuyOrderDao;
import com.vvd.infrastructure.dao.IGroupBuyOrderListDao;
import com.vvd.infrastructure.dao.INotifyTaskDao;
import com.vvd.infrastructure.dao.po.GroupBuyActivity;
import com.vvd.infrastructure.dao.po.GroupBuyOrder;
import com.vvd.infrastructure.dao.po.GroupBuyOrderList;
import com.vvd.infrastructure.dao.po.NotifyTask;
import com.vvd.infrastructure.dcc.DCCService;
import com.vvd.domain.activity.model.entity.UserGroupBuyOrderDetailEntity;
import com.vvd.infrastructure.redis.IRedisService;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import com.vvd.types.common.Constants;
import com.vvd.types.enums.ActivityStatusEnumVO;
import com.vvd.types.enums.GroupBuyOrderEnumVO;
import com.vvd.types.enums.ResponseCode;
import com.vvd.types.exception.AppException;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import javax.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.RandomStringUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import com.vvd.domain.trade.model.aggregate.GroupBuyRefundAggregate;
import com.vvd.domain.trade.model.entity.TradeRefundOrderEntity;
import com.vvd.domain.trade.model.valobj.NotifyConfigVO;
import com.vvd.domain.trade.model.valobj.NotifyTypeEnumVO;
import java.math.BigDecimal;
import com.vvd.domain.trade.model.valobj.RefundTypeEnumVO;
import com.vvd.domain.trade.model.valobj.TaskNotifyCategoryEnumVO;


/**
 * @author hanjiazhi
 * @description
 * @create 2026/11/26 21:25
 */
@Slf4j
@Repository
public class TradeRepository implements ITradeRepository {

    @Resource
    private IGroupBuyOrderDao groupBuyOrderDao;

    @Resource
    private IGroupBuyOrderListDao groupBuyOrderListDao;

    @Resource
    private IGroupBuyActivityDao groupBuyActivityDao;

    @Resource
    private INotifyTaskDao notifyTaskDao;

    @Resource
    private DCCService dccService;

    @Resource
    private IRedisService redisService;


    @Value("${spring.rabbitmq.config.producer.topic_team_success.routing_key}")
    private String topic_team_success;

    @Value("${spring.rabbitmq.config.producer.topic_team_refund.routing_key}")
    private String topic_team_refund;


    @Override
    public MarketPayOrderEntity queryMarketPayOrderEntityByOutTradeNo(String userId, String outTradeNo) {
        GroupBuyOrderList groupBuyOrderListReq = new GroupBuyOrderList();
        groupBuyOrderListReq.setUserId(userId);
        groupBuyOrderListReq.setOutTradeNo(outTradeNo);
        GroupBuyOrderList groupBuyOrderListRes = groupBuyOrderListDao.queryGroupBuyOrderRecordByOutTradeNo(
            groupBuyOrderListReq);
        if (null == groupBuyOrderListRes) {
            return null;
        }

        return MarketPayOrderEntity.builder()
            .orderId(groupBuyOrderListRes.getOrderId())
            .originalPrice(groupBuyOrderListRes.getOriginalPrice())
            .deductionPrice(groupBuyOrderListRes.getDeductionPrice())
            .payPrice(groupBuyOrderListRes.getPayPrice())
            .tradeOrderStatusEnumVO(TradeOrderStatusEnumVO.valueOf(groupBuyOrderListRes.getStatus()))
            .teamId(groupBuyOrderListRes.getTeamId())
            .build();
    }


    @Transactional(timeout = 500)
    @Override
    public MarketPayOrderEntity lockMarketPayOrder(GroupBuyOrderAggregate groupBuyOrderAggregate) {
        // 获取用户历史已参与次数，用于拼接本次订单的防刷唯一键 biz_id
        Integer userTakeOrderCount = groupBuyOrderAggregate.getUserTakeOrderCount();
        if (null == userTakeOrderCount) {
            userTakeOrderCount = 0;
        }

        // 聚合对象信息
        UserEntity userEntity = groupBuyOrderAggregate.getUserEntity();
        PayActivityEntity payActivityEntity = groupBuyOrderAggregate.getPayActivityEntity();
        PayDiscountEntity payDiscountEntity = groupBuyOrderAggregate.getPayDiscountEntity();

        // 计算实付价（兼容未传 payPrice 的历史单测：按 originalPrice - deductionPrice 兜底）
        BigDecimal payPrice = payDiscountEntity.getPayPrice();
        if (null == payPrice) {
            if (null != payDiscountEntity.getOriginalPrice() && null != payDiscountEntity.getDeductionPrice()) {
                payPrice = payDiscountEntity.getOriginalPrice().subtract(payDiscountEntity.getDeductionPrice());
            } else {
                payPrice = payDiscountEntity.getDeductionPrice();
            }
        }

        NotifyConfigVO notifyConfigVO = payDiscountEntity.getNotifyConfigVO();
        String notifyType = (null != notifyConfigVO && null != notifyConfigVO.getNotifyType())
            ? notifyConfigVO.getNotifyType().getCode() : NotifyTypeEnumVO.HTTP.getCode();
        String notifyUrl = (null != notifyConfigVO && StringUtils.isNotBlank(notifyConfigVO.getNotifyUrl()))
            ? notifyConfigVO.getNotifyUrl() : null;

        String teamId = payActivityEntity.getTeamId();

        if (StringUtils.isBlank(teamId)) {
            teamId = RandomStringUtils.randomNumeric(8);

            // 计算拼团有效时间窗：以当前时间为起点，按活动配置的 validTime（默认 15 分钟）推算截止时间
            Date currentDate = new Date();
            Calendar calendar = Calendar.getInstance();
            calendar.setTime(currentDate);
            Integer validTime = null != payActivityEntity.getValidTime() ? payActivityEntity.getValidTime() : 15;
            calendar.add(Calendar.MINUTE, validTime);

            // 构建拼团主单（落库真实实付价、有效时间窗以及 HTTP/MQ 回调配置）
            GroupBuyOrder groupBuyOrder = GroupBuyOrder.builder()
                .teamId(teamId)
                .activityId(payActivityEntity.getActivityId())
                .source(payDiscountEntity.getSource())
                .channel(payDiscountEntity.getChannel())
                .originalPrice(payDiscountEntity.getOriginalPrice())
                .deductionPrice(payDiscountEntity.getDeductionPrice())
                .payPrice(payPrice)
                .targetCount(payActivityEntity.getTargetCount())
                .completeCount(0)
                .lockCount(1)
                .validStartTime(currentDate)
                .validEndTime(calendar.getTime())
                .notifyType(notifyType)
                .notifyUrl(notifyUrl)
                .build();

            groupBuyOrderDao.insert(groupBuyOrder);
        } else {
            int updateAddLockCount = groupBuyOrderDao.updateAddLockCount(teamId);
            if (1 != updateAddLockCount) {
                throw new AppException(ResponseCode.E0011);
            }
        }

        // 使用 RandomStringUtils.randomNumeric 替代公司里使用的雪花算法UUID
        String orderId = RandomStringUtils.randomNumeric(12);
        GroupBuyOrderList groupBuyOrderListReq = GroupBuyOrderList.builder()
            .userId(userEntity.getUserId())
            .teamId(teamId)
            .orderId(orderId)
            .activityId(payActivityEntity.getActivityId())
            .startTime(payActivityEntity.getStartTime())
            .endTime(payActivityEntity.getEndTime())
            .goodsId(payDiscountEntity.getGoodsId())
            .source(payDiscountEntity.getSource())
            .channel(payDiscountEntity.getChannel())
            .originalPrice(payDiscountEntity.getOriginalPrice())
            .deductionPrice(payDiscountEntity.getDeductionPrice())
            .payPrice(payPrice)
            .status(TradeOrderStatusEnumVO.CREATE.getCode())
            .outTradeNo(payDiscountEntity.getOutTradeNo())
            .bizId(payActivityEntity.getActivityId() + Constants.UNDERLINE + userEntity.getUserId()
                + Constants.UNDERLINE + (userTakeOrderCount + 1))
            .build();
        try {
            // 写入拼团记录
            groupBuyOrderListDao.insert(groupBuyOrderListReq);
        } catch (DuplicateKeyException e) {
            throw new AppException(ResponseCode.INDEX_EXCEPTION);
        }

        return MarketPayOrderEntity.builder()
            .orderId(orderId)
            .originalPrice(payDiscountEntity.getOriginalPrice())
            .deductionPrice(payDiscountEntity.getDeductionPrice())
            .payPrice(payPrice)
            .tradeOrderStatusEnumVO(TradeOrderStatusEnumVO.CREATE)
            .teamId(teamId)
            .build();
    }

    @Override
    public GroupBuyProgressVO queryGroupBuyProgress(String teamId) {

        GroupBuyOrder groupBuyOrder = groupBuyOrderDao.queryGroupBuyProgress(teamId);

        if (null == groupBuyOrder) {
            return null;
        }
        return GroupBuyProgressVO.builder()
            .targetCount(groupBuyOrder.getTargetCount())
            .completeCount(groupBuyOrder.getCompleteCount())
            .lockCount(groupBuyOrder.getLockCount())
            .build();
    }

    /**
     * 根据活动ID查询拼团活动实体，并将数据库的整型状态转换为领域状态枚举
     *
     * @param activityId 活动ID
     * @return 拼团活动领域实体，查无记录时返回 null
     */
    @Override
    public GroupBuyActivityEntity queryGroupBuyActivityEntityByActivityId(Long activityId) {
        GroupBuyActivity groupBuyActivity = groupBuyActivityDao.queryGroupBuyActivityByActivityId(activityId);
        if (null == groupBuyActivity) {
            return null;
        }
        return GroupBuyActivityEntity.builder()
            .activityId(groupBuyActivity.getActivityId())
            .activityName(groupBuyActivity.getActivityName())
            .discountId(groupBuyActivity.getDiscountId())
            .groupType(groupBuyActivity.getGroupType())
            .takeLimitCount(groupBuyActivity.getTakeLimitCount())
            .target(groupBuyActivity.getTarget())
            .validTime(groupBuyActivity.getValidTime())
            .status(ActivityStatusEnumVO.valueOf(groupBuyActivity.getStatus()))
            .startTime(groupBuyActivity.getStartTime())
            .endTime(groupBuyActivity.getEndTime())
            .tagId(groupBuyActivity.getTagId())
            .tagScope(groupBuyActivity.getTagScope())
            .build();
    }

    /**
     * 统计指定用户在某个拼团活动下的已参与订单数
     *
     * @param activityId 活动ID
     * @param userId     用户ID
     * @return 用户已参与次数
     */
    @Override
    public Integer queryOrderCountByActivityId(Long activityId, String userId) {
        GroupBuyOrderList groupBuyOrderListReq = new GroupBuyOrderList();
        groupBuyOrderListReq.setActivityId(activityId);
        groupBuyOrderListReq.setUserId(userId);
        return groupBuyOrderListDao.queryOrderCountByActivityId(groupBuyOrderListReq);
    }

    /**
     * 根据拼团组队ID查询拼团主单领域实体
     *
     * @param teamId 拼单组队ID
     * @return 拼团组队实体，查无记录时返回 null
     */
    @Override
    public GroupBuyTeamEntity queryGroupBuyTeamByTeamId(String teamId) {
        GroupBuyOrder groupBuyOrder = groupBuyOrderDao.queryGroupBuyTeamByTeamId(teamId);
        if (null == groupBuyOrder) {
            return null;
        }
        NotifyTypeEnumVO notifyTypeEnum = StringUtils.isNotBlank(groupBuyOrder.getNotifyType())
            ? NotifyTypeEnumVO.valueOf(groupBuyOrder.getNotifyType().toUpperCase())
            : NotifyTypeEnumVO.HTTP;
        return GroupBuyTeamEntity.builder()
            .teamId(groupBuyOrder.getTeamId())
            .activityId(groupBuyOrder.getActivityId())
            .targetCount(groupBuyOrder.getTargetCount())
            .completeCount(groupBuyOrder.getCompleteCount())
            .lockCount(groupBuyOrder.getLockCount())
            .status(GroupBuyOrderEnumVO.valueOf(groupBuyOrder.getStatus()))
            .validStartTime(groupBuyOrder.getValidStartTime())
            .validEndTime(groupBuyOrder.getValidEndTime())
            .notifyUrl(groupBuyOrder.getNotifyUrl())
            .notifyConfigVO(NotifyConfigVO.builder()
                .notifyType(notifyTypeEnum)
                .notifyUrl(groupBuyOrder.getNotifyUrl())
                .notifyMQ(topic_team_success)
                .build())
            .build();
    }

    /**
     * 在同一本地事务中完成交易结算：推进明细完成 -> 累加完成数 -> 满员时推进主单完成并写入本地回调任务表
     *
     * @param groupBuyTeamSettlementAggregate 拼团结算聚合对象
     * @return true 表示本单触发满员成团并已写入回调任务，false 表示仍未满员
     */
    @Transactional(timeout = 500)
    @Override
    public boolean settlementMarketPayOrder(GroupBuyTeamSettlementAggregate groupBuyTeamSettlementAggregate) {
        UserEntity userEntity = groupBuyTeamSettlementAggregate.getUserEntity();
        GroupBuyTeamEntity groupBuyTeamEntity = groupBuyTeamSettlementAggregate.getGroupBuyTeamEntity();
        TradePaySuccessEntity tradePaySuccessEntity = groupBuyTeamSettlementAggregate.getTradePaySuccessEntity();

        // 1. 更新用户拼单明细状态：0(初始锁定) -> 1(消费完成)，记录真实支付时间
        GroupBuyOrderList groupBuyOrderListReq = new GroupBuyOrderList();
        groupBuyOrderListReq.setUserId(userEntity.getUserId());
        groupBuyOrderListReq.setOutTradeNo(tradePaySuccessEntity.getOutTradeNo());
        groupBuyOrderListReq.setOutTradeTime(tradePaySuccessEntity.getOutTradeTime());

        int updateOrderListStatusCount = groupBuyOrderListDao.updateOrderStatus2COMPLETE(groupBuyOrderListReq);
        if (1 != updateOrderListStatusCount) {
            throw new AppException(ResponseCode.UPDATE_ZERO);
        }

        // 2. 累加拼团主单已完成人数（SQL 内带 complete_count < target_count 条件防并发超加）
        int updateAddCount = groupBuyOrderDao.updateAddCompleteCount(groupBuyTeamEntity.getTeamId());
        if (1 != updateAddCount) {
            throw new AppException(ResponseCode.UPDATE_ZERO);
        }

        // 3. 若本次支付刚好凑齐最后 1 人，则在同事务内将主单置为完成，并写入本地消息表 notify_task
        if (groupBuyTeamEntity.getTargetCount() - groupBuyTeamEntity.getCompleteCount() == 1) {
            int updateOrderStatusCount = groupBuyOrderDao.updateOrderStatus2COMPLETE(groupBuyTeamEntity.getTeamId());
            if (1 != updateOrderStatusCount) {
                throw new AppException(ResponseCode.UPDATE_ZERO);
            }

            // 查询该团所有已支付完成的外部单号列表，作为成团回调的业务载荷
            List<String> outTradeNoList = groupBuyOrderListDao.queryGroupBuyCompleteOrderOutTradeNoListByTeamId(
                groupBuyTeamEntity.getTeamId());

            // 按拼团主单记录的回调配置（HTTP 或 MQ）组装本地消息任务，uuid 按 teamId_trade_settlement 唯一防重
            NotifyConfigVO notifyConfigVO = groupBuyTeamEntity.getNotifyConfigVO();
            String notifyType = (null != notifyConfigVO && null != notifyConfigVO.getNotifyType())
                ? notifyConfigVO.getNotifyType().getCode() : NotifyTypeEnumVO.HTTP.getCode();
            String notifyUrl = (null != notifyConfigVO && StringUtils.isNotBlank(notifyConfigVO.getNotifyUrl()))
                ? notifyConfigVO.getNotifyUrl()
                : (StringUtils.isNotBlank(groupBuyTeamEntity.getNotifyUrl()) ? groupBuyTeamEntity.getNotifyUrl() : "暂无");
            String notifyMQ = (null != notifyConfigVO && StringUtils.isNotBlank(notifyConfigVO.getNotifyMQ()))
                ? notifyConfigVO.getNotifyMQ() : topic_team_success;

            NotifyTask notifyTask = new NotifyTask();
            notifyTask.setActivityId(groupBuyTeamEntity.getActivityId());
            notifyTask.setTeamId(groupBuyTeamEntity.getTeamId());
            notifyTask.setNotifyCategory("trade_settlement");
            notifyTask.setNotifyType(notifyType);
            notifyTask.setNotifyUrl(NotifyTypeEnumVO.HTTP.getCode().equals(notifyType) ? notifyUrl : "暂无");
            notifyTask.setNotifyCount(0);
            notifyTask.setNotifyStatus(0);
            notifyTask.setNotifyMQ(NotifyTypeEnumVO.MQ.getCode().equals(notifyType) ? notifyMQ : topic_team_success);
            notifyTask.setUuid(groupBuyTeamEntity.getTeamId() + Constants.UNDERLINE + "trade_settlement");
            notifyTask.setParameterJson(JSON.toJSONString(new HashMap<String, Object>() {{
                put("teamId", groupBuyTeamEntity.getTeamId());
                put("outTradeNoList", outTradeNoList);
            }}));

            notifyTaskDao.insert(notifyTask);
            return true;
        }

        return false;
    }

    /**
     * 判断渠道来源是否命中 DCC 动态黑名单
     *
     * @param source  渠道
     * @param channel 来源
     * @return true 拦截，false 放行
     */
    @Override
    public boolean isSCBlackIntercept(String source, String channel) {
        return dccService.isSCBlackIntercept(source, channel);
    }

    /**
     * 查询全部未完成的回调任务并转换为领域实体列表
     *
     * @return 待执行回调任务实体列表
     */
    @Override
    public List<NotifyTaskEntity> queryUnExecutedNotifyTaskList() {
        List<NotifyTask> notifyTaskList = notifyTaskDao.queryUnExecutedNotifyTaskList();
        return convertNotifyTaskList(notifyTaskList);
    }

    /**
     * 查询指定拼团队伍下未完成的回调任务并转换为领域实体列表
     *
     * @param teamId 拼单组队ID
     * @return 待执行回调任务实体列表
     */
    @Override
    public List<NotifyTaskEntity> queryUnExecutedNotifyTaskList(String teamId) {
        List<NotifyTask> notifyTaskList = notifyTaskDao.queryUnExecutedNotifyTaskListByTeamId(teamId);
        return convertNotifyTaskList(notifyTaskList);
    }

    /**
     * 更新回调任务状态为“完成”
     *
     * @param notifyTaskEntity 回调任务实体
     * @return 更新影响行数
     */
    @Override
    public int updateNotifyTaskStatusSuccess(NotifyTaskEntity notifyTaskEntity) {
        NotifyTask notifyTask = NotifyTask.builder()
            .teamId(notifyTaskEntity.getTeamId())
            .uuid(notifyTaskEntity.getUuid())
            .build();
        return notifyTaskDao.updateNotifyTaskStatusSuccess(notifyTask);
    }

    /**
     * 更新回调任务状态为“失败”
     *
     * @param notifyTaskEntity 回调任务实体
     * @return 更新影响行数
     */
    @Override
    public int updateNotifyTaskStatusError(NotifyTaskEntity notifyTaskEntity) {
        NotifyTask notifyTask = NotifyTask.builder()
            .teamId(notifyTaskEntity.getTeamId())
            .uuid(notifyTaskEntity.getUuid())
            .build();
        return notifyTaskDao.updateNotifyTaskStatusError(notifyTask);
    }

    /**
     * 更新回调任务状态为“重试”
     *
     * @param notifyTaskEntity 回调任务实体
     * @return 更新影响行数
     */
    @Override
    public int updateNotifyTaskStatusRetry(NotifyTaskEntity notifyTaskEntity) {
        NotifyTask notifyTask = NotifyTask.builder()
            .teamId(notifyTaskEntity.getTeamId())
            .uuid(notifyTaskEntity.getUuid())
            .build();
        return notifyTaskDao.updateNotifyTaskStatusRetry(notifyTask);
    }

    /**
     * 将持久化对象列表转换为领域实体列表
     */
    private List<NotifyTaskEntity> convertNotifyTaskList(List<NotifyTask> notifyTaskList) {
        if (null == notifyTaskList || notifyTaskList.isEmpty()) {
            return new ArrayList<>();
        }
        List<NotifyTaskEntity> result = new ArrayList<>(notifyTaskList.size());
        for (NotifyTask notifyTask : notifyTaskList) {
            result.add(NotifyTaskEntity.builder()
                .teamId(notifyTask.getTeamId())
                .notifyType(notifyTask.getNotifyType())
                .notifyMQ(notifyTask.getNotifyMQ())
                .notifyUrl(notifyTask.getNotifyUrl())
                .notifyCount(notifyTask.getNotifyCount())
                .parameterJson(notifyTask.getParameterJson())
                .uuid(notifyTask.getUuid())
                .build());
        }
        return result;
    }

    /**
     * 按用户ID和外部交易单号查询全状态拼单明细（供退单责任链做状态路由与幂等判断）
     *
     * @param userId     用户ID
     * @param outTradeNo 外部交易单号
     * @return 拼单预购订单实体，不存在返回 null
     */
    @Override
    public MarketPayOrderEntity queryMarketPayOrderEntityByOutTradeNoForRefund(String userId, String outTradeNo) {
        GroupBuyOrderList groupBuyOrderListReq = new GroupBuyOrderList();
        groupBuyOrderListReq.setUserId(userId);
        groupBuyOrderListReq.setOutTradeNo(outTradeNo);
        GroupBuyOrderList groupBuyOrderListRes =
            groupBuyOrderListDao.queryGroupBuyOrderRecordByOutTradeNoForRefund(groupBuyOrderListReq);
        if (null == groupBuyOrderListRes) {
            return null;
        }
        return MarketPayOrderEntity.builder()
            .orderId(groupBuyOrderListRes.getOrderId())
            .originalPrice(groupBuyOrderListRes.getOriginalPrice())
            .deductionPrice(groupBuyOrderListRes.getDeductionPrice())
            .payPrice(groupBuyOrderListRes.getPayPrice())
            .tradeOrderStatusEnumVO(TradeOrderStatusEnumVO.valueOf(groupBuyOrderListRes.getStatus()))
            .teamId(groupBuyOrderListRes.getTeamId())
            .build();
    }

    /**
     * 事务落库-未支付且未成团退单：关闭明细(0->2) -> 主单锁单量-1 -> 写入退单 MQ 本地任务
     *
     * @param groupBuyRefundAggregate 拼团退单聚合根
     * @return 本地通知任务实体
     */
    @Transactional(timeout = 5000)
    @Override
    public NotifyTaskEntity unpaid2Refund(GroupBuyRefundAggregate groupBuyRefundAggregate) {
        TradeRefundOrderEntity tradeRefundOrderEntity = groupBuyRefundAggregate.getTradeRefundOrderEntity();
        GroupBuyProgressVO groupBuyProgress = groupBuyRefundAggregate.getGroupBuyProgress();

        // 1. 乐观更新个人明细状态：0(初始锁定) -> 2(退单关闭)；保留 userId 便于未来分库分表路由
        GroupBuyOrderList groupBuyOrderListReq = new GroupBuyOrderList();
        groupBuyOrderListReq.setUserId(tradeRefundOrderEntity.getUserId());
        groupBuyOrderListReq.setOrderId(tradeRefundOrderEntity.getOrderId());
        int updateUnpaid2RefundCount = groupBuyOrderListDao.unpaid2Refund(groupBuyOrderListReq);
        if (1 != updateUnpaid2RefundCount) {
            log.error("逆向流程-unpaid2Refund，更新订单状态(退单)失败 userId:{} orderId:{}",
                tradeRefundOrderEntity.getUserId(), tradeRefundOrderEntity.getOrderId());
            throw new AppException(ResponseCode.UPDATE_ZERO);
        }

        // 2. 扣减拼团主单锁单量
        GroupBuyOrder groupBuyOrderReq = new GroupBuyOrder();
        groupBuyOrderReq.setTeamId(tradeRefundOrderEntity.getTeamId());
        groupBuyOrderReq.setLockCount(groupBuyProgress.getLockCount());
        int updateTeamUnpaid2Refund = groupBuyOrderDao.unpaid2Refund(groupBuyOrderReq);
        if (1 != updateTeamUnpaid2Refund) {
            log.error("逆向流程-unpaid2Refund，更新组队记录(退单)失败 userId:{} teamId:{}",
                tradeRefundOrderEntity.getUserId(), tradeRefundOrderEntity.getTeamId());
            throw new AppException(ResponseCode.UPDATE_ZERO);
        }

        // 3. 同事务写入本地消息任务表，保证退单成功与 MQ 通知最终一致
        return buildAndInsertRefundNotifyTask(tradeRefundOrderEntity,
            TaskNotifyCategoryEnumVO.TRADE_UNPAID2REFUND, RefundTypeEnumVO.UNPAID_UNLOCK);
    }

    /**
     * 事务落库-已支付且未成团退单：关闭明细(1->2) -> 主单锁单量-1 & 完成量-1 -> 写入退单 MQ 本地任务
     *
     * @param groupBuyRefundAggregate 拼团退单聚合根
     * @return 本地通知任务实体
     */
    @Transactional(timeout = 5000)
    @Override
    public NotifyTaskEntity paid2Refund(GroupBuyRefundAggregate groupBuyRefundAggregate) {
        TradeRefundOrderEntity tradeRefundOrderEntity = groupBuyRefundAggregate.getTradeRefundOrderEntity();
        GroupBuyProgressVO groupBuyProgress = groupBuyRefundAggregate.getGroupBuyProgress();

        // 1. 乐观更新个人明细状态：1(消费完成) -> 2(退单关闭)
        GroupBuyOrderList groupBuyOrderListReq = new GroupBuyOrderList();
        groupBuyOrderListReq.setUserId(tradeRefundOrderEntity.getUserId());
        groupBuyOrderListReq.setOrderId(tradeRefundOrderEntity.getOrderId());
        int updatePaid2RefundCount = groupBuyOrderListDao.paid2Refund(groupBuyOrderListReq);
        if (1 != updatePaid2RefundCount) {
            log.error("逆向流程-paid2Refund，更新订单状态(退单)失败 userId:{} orderId:{}",
                tradeRefundOrderEntity.getUserId(), tradeRefundOrderEntity.getOrderId());
            throw new AppException(ResponseCode.UPDATE_ZERO);
        }

        // 2. 同步扣减拼团主单锁单量与完成量
        GroupBuyOrder groupBuyOrderReq = new GroupBuyOrder();
        groupBuyOrderReq.setTeamId(tradeRefundOrderEntity.getTeamId());
        groupBuyOrderReq.setLockCount(groupBuyProgress.getLockCount());
        groupBuyOrderReq.setCompleteCount(groupBuyProgress.getCompleteCount());
        int updateTeamPaid2Refund = groupBuyOrderDao.paid2Refund(groupBuyOrderReq);
        if (1 != updateTeamPaid2Refund) {
            log.error("逆向流程-paid2Refund，更新组队记录(退单)失败 userId:{} teamId:{}",
                tradeRefundOrderEntity.getUserId(), tradeRefundOrderEntity.getTeamId());
            throw new AppException(ResponseCode.UPDATE_ZERO);
        }

        // 3. 同事务写入本地消息任务表
        return buildAndInsertRefundNotifyTask(tradeRefundOrderEntity,
            TaskNotifyCategoryEnumVO.TRADE_PAID2REFUND, RefundTypeEnumVO.PAID_UNFORMED);
    }

    /**
     * 事务落库-已支付且已成团退单：关闭明细(1->2) -> 主单扣减进度并置 FAIL/COMPLETE_FAIL -> 写入退单 MQ 本地任务
     *
     * @param groupBuyRefundAggregate 拼团退单聚合根
     * @return 本地通知任务实体
     */
    @Transactional(timeout = 5000)
    @Override
    public NotifyTaskEntity paidTeam2Refund(GroupBuyRefundAggregate groupBuyRefundAggregate) {
        TradeRefundOrderEntity tradeRefundOrderEntity = groupBuyRefundAggregate.getTradeRefundOrderEntity();
        GroupBuyProgressVO groupBuyProgress = groupBuyRefundAggregate.getGroupBuyProgress();
        GroupBuyOrderEnumVO groupBuyOrderEnumVO = groupBuyRefundAggregate.getGroupBuyOrderEnumVO();

        // 1. 乐观更新个人明细状态：1(消费完成) -> 2(退单关闭)
        GroupBuyOrderList groupBuyOrderListReq = new GroupBuyOrderList();
        groupBuyOrderListReq.setUserId(tradeRefundOrderEntity.getUserId());
        groupBuyOrderListReq.setOrderId(tradeRefundOrderEntity.getOrderId());
        int updatePaid2RefundCount = groupBuyOrderListDao.paidTeam2Refund(groupBuyOrderListReq);
        if (1 != updatePaid2RefundCount) {
            log.error("逆向流程-paidTeam2Refund，更新订单状态(退单)失败 userId:{} orderId:{}",
                tradeRefundOrderEntity.getUserId(), tradeRefundOrderEntity.getOrderId());
            throw new AppException(ResponseCode.UPDATE_ZERO);
        }

        // 2. 按目标状态更新拼团主单：还有其他成员置 COMPLETE_FAIL(3)，最后一人也退单置 FAIL(2)
        GroupBuyOrder groupBuyOrderReq = new GroupBuyOrder();
        groupBuyOrderReq.setTeamId(tradeRefundOrderEntity.getTeamId());
        groupBuyOrderReq.setLockCount(groupBuyProgress.getLockCount());
        groupBuyOrderReq.setCompleteCount(groupBuyProgress.getCompleteCount());

        if (GroupBuyOrderEnumVO.COMPLETE_FAIL.equals(groupBuyOrderEnumVO)) {
            int updateTeamPaid2Refund = groupBuyOrderDao.paidTeam2Refund(groupBuyOrderReq);
            if (1 != updateTeamPaid2Refund) {
                log.error("逆向流程-paidTeam2Refund，更新组队记录(完成含退单)失败 userId:{} teamId:{}",
                    tradeRefundOrderEntity.getUserId(), tradeRefundOrderEntity.getTeamId());
                throw new AppException(ResponseCode.UPDATE_ZERO);
            }
        } else if (GroupBuyOrderEnumVO.FAIL.equals(groupBuyOrderEnumVO)) {
            int updateTeamPaid2RefundFail = groupBuyOrderDao.paidTeam2RefundFail(groupBuyOrderReq);
            if (1 != updateTeamPaid2RefundFail) {
                log.error("逆向流程-paidTeam2RefundFail，更新组队记录(失败)失败 userId:{} teamId:{}",
                    tradeRefundOrderEntity.getUserId(), tradeRefundOrderEntity.getTeamId());
                throw new AppException(ResponseCode.UPDATE_ZERO);
            }
        } else {
            throw new AppException(ResponseCode.ILLEGAL_PARAMETER);
        }

        // 3. 同事务写入本地消息任务表
        return buildAndInsertRefundNotifyTask(tradeRefundOrderEntity,
            TaskNotifyCategoryEnumVO.TRADE_PAID_TEAM2REFUND, RefundTypeEnumVO.PAID_FORMED);
    }

    /**
     * 组装并落库退单本地消息任务（uuid 按 teamId_category_orderId 唯一，防止同团多笔退单冲突）
     */
    private NotifyTaskEntity buildAndInsertRefundNotifyTask(TradeRefundOrderEntity tradeRefundOrderEntity,
        TaskNotifyCategoryEnumVO category,
        RefundTypeEnumVO refundType) {
        NotifyTask notifyTask = new NotifyTask();
        notifyTask.setActivityId(tradeRefundOrderEntity.getActivityId());
        notifyTask.setTeamId(tradeRefundOrderEntity.getTeamId());
        notifyTask.setNotifyCategory(category.getCode());
        notifyTask.setNotifyType(NotifyTypeEnumVO.MQ.getCode());
        notifyTask.setNotifyMQ(topic_team_refund);
        notifyTask.setNotifyCount(0);
        notifyTask.setNotifyStatus(0);
        notifyTask.setUuid(tradeRefundOrderEntity.getTeamId()
            + Constants.UNDERLINE + category.getCode()
            + Constants.UNDERLINE + tradeRefundOrderEntity.getOrderId());
        notifyTask.setParameterJson(JSON.toJSONString(new HashMap<String, Object>() {{
            put("type", refundType.getCode());
            put("userId", tradeRefundOrderEntity.getUserId());
            put("teamId", tradeRefundOrderEntity.getTeamId());
            put("orderId", tradeRefundOrderEntity.getOrderId());
            put("outTradeNo", tradeRefundOrderEntity.getOutTradeNo());
            put("activityId", tradeRefundOrderEntity.getActivityId());
        }}));

        notifyTaskDao.insert(notifyTask);

        return NotifyTaskEntity.builder()
            .teamId(notifyTask.getTeamId())
            .notifyType(notifyTask.getNotifyType())
            .notifyMQ(notifyTask.getNotifyMQ())
            .notifyCount(notifyTask.getNotifyCount())
            .parameterJson(notifyTask.getParameterJson())
            .uuid(notifyTask.getUuid())
            .build();
    }

    /**
     * 退单成功后通过 Redis 幂等累加拼团队伍锁单恢复计数（按 orderId 加 30 天防重锁，异常时释放锁允许 MQ 重试）
     *
     * @param recoveryTeamStockKey 队伍恢复额度 Redis Key
     * @param orderId              预购订单ID
     */
    @Override
    public void refund2AddRecovery(String recoveryTeamStockKey, String orderId) {
        if (StringUtils.isBlank(recoveryTeamStockKey) || StringUtils.isBlank(orderId)) {
            return;
        }

        // 以 orderId 作为防重键，避免 RabbitMQ 重复投递导致同一笔退单被多次恢复库存
        String lockKey = "refund_lock_" + orderId;
        Boolean lockAcquired = redisService.setNx(lockKey, 30L, TimeUnit.DAYS);
        if (!Boolean.TRUE.equals(lockAcquired)) {
            log.warn("订单 {} 锁单恢复已执行或正在处理中，跳过重复恢复", orderId);
            return;
        }

        try {
            redisService.incr(recoveryTeamStockKey);
            log.info("订单 {} 恢复锁单库存成功 recoveryTeamStockKey:{}", orderId, recoveryTeamStockKey);
        } catch (Exception e) {
            log.error("订单 {} 恢复锁单库存失败 recoveryTeamStockKey:{}", orderId, recoveryTeamStockKey, e);
            // 仅在 incr 失败时移除防重锁，允许 MQ 消费重试再次恢复
            redisService.remove(lockKey);
            throw e;
        }
    }

    /**
     * 扫描超时未支付的拼单明细并批量关联拼团主单，组装为领域实体列表
     *
     * @return 超时未支付拼单明细列表
     */
    @Override
    public List<UserGroupBuyOrderDetailEntity> queryTimeoutUnpaidOrderList() {
        List<GroupBuyOrderList> groupBuyOrderLists = groupBuyOrderListDao.queryTimeoutUnpaidOrderList();
        if (null == groupBuyOrderLists || groupBuyOrderLists.isEmpty()) {
            return new ArrayList<>();
        }

        // 1. 提取去重 teamId 集合，一次性 IN 批量查主单，避免 N+1 查询
        Set<String> teamIds = groupBuyOrderLists.stream()
            .map(GroupBuyOrderList::getTeamId)
            .collect(Collectors.toSet());
        List<GroupBuyOrder> groupBuyOrders = groupBuyOrderDao.queryGroupBuyTeamByTeamIds(teamIds);
        if (null == groupBuyOrders || groupBuyOrders.isEmpty()) {
            return new ArrayList<>();
        }

        Map<String, GroupBuyOrder> groupBuyOrderMap = groupBuyOrders.stream()
            .collect(Collectors.toMap(GroupBuyOrder::getTeamId, order -> order, (existing, replacement) -> existing));

        // 2. 拼装超时未支付明细列表
        List<UserGroupBuyOrderDetailEntity> result = new ArrayList<>(groupBuyOrderLists.size());
        for (GroupBuyOrderList orderList : groupBuyOrderLists) {
            GroupBuyOrder team = groupBuyOrderMap.get(orderList.getTeamId());
            if (null == team) {
                continue;
            }
            result.add(UserGroupBuyOrderDetailEntity.builder()
                .userId(orderList.getUserId())
                .teamId(team.getTeamId())
                .activityId(team.getActivityId())
                .targetCount(team.getTargetCount())
                .completeCount(team.getCompleteCount())
                .lockCount(team.getLockCount())
                .validStartTime(team.getValidStartTime())
                .validEndTime(team.getValidEndTime())
                .outTradeNo(orderList.getOutTradeNo())
                .source(orderList.getSource())
                .channel(orderList.getChannel())
                .build());
        }
        return result;
    }

    /**
     * 抢占拼团队伍 Redis 缓存库存名额（无锁 incr + 恢复量补偿 + 槽位 setNx 兜底）
     *
     * @param teamStockKey         队伍锁单占坑计数 Key
     * @param recoveryTeamStockKey 队伍失败/退单恢复计数 Key
     * @param target               拼团目标成团人数
     * @param validTime            拼团有效时长（分钟）
     * @return true 表示占坑成功可进入落库，false 表示缓存名额已满或槽位冲突
     */
    @Override
    public boolean occupyTeamStock(String teamStockKey, String recoveryTeamStockKey, Integer target,
        Integer validTime) {
        // 1. 读取失败/退单恢复量（由落库异常回补或 Day 6 退单 MQ 异步写入，空值按 0 处理）
        Long recoveryCount = redisService.getAtomicLong(recoveryTeamStockKey);
        recoveryCount = null == recoveryCount ? 0L : recoveryCount;

        // 2. 原子自增并 +1（团长首次开团已占第 1 个名额且不经过此 key，故参团序号从 2 起算）
        long occupy = redisService.incr(teamStockKey) + 1;

        // 3. 超出“目标人数 + 恢复量”时立即 decr 回退，避免超量请求将计数虚高导致后续退单恢复后也抢不到
        if (occupy > target + recoveryCount) {
            redisService.decr(teamStockKey);
            return false;
        }

        // 4. 给每个占坑序号加槽位兜底锁，防止集群异常导致重复序号；TTL 延后 60 分钟便于线上排查
        String lockKey = teamStockKey + Constants.UNDERLINE + occupy;
        int lockMinutes = (null == validTime ? 15 : validTime) + 60;
        Boolean lock = redisService.setNx(lockKey, lockMinutes, TimeUnit.MINUTES);
        if (!Boolean.TRUE.equals(lock)) {
            log.warn("组队库存槽位兜底加锁失败 lockKey:{}", lockKey);
            return false;
        }

        return true;
    }

    /**
     * 落库失败时回补拼团队伍 Redis 缓存恢复量（recoveryTeamStockKey + 1）
     *
     * @param recoveryTeamStockKey 队伍恢复计数 Key（开团场景为空，直接忽略）
     * @param validTime            拼团有效时长（分钟）
     */
    @Override
    public void recoveryTeamStock(String recoveryTeamStockKey, Integer validTime) {
        // 首次开团没有 teamId，未走占坑计数，无需回补
        if (StringUtils.isBlank(recoveryTeamStockKey)) {
            return;
        }

        redisService.incr(recoveryTeamStockKey);
    }

}
