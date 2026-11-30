package com.vvd.infrastructure.adapter.port;

import com.vvd.domain.trade.adapter.port.ITradePort;
import com.vvd.domain.trade.model.entity.NotifyTaskEntity;
import com.vvd.domain.trade.model.valobj.NotifyTypeEnumVO;
import com.vvd.infrastructure.event.EventPublisher;
import com.vvd.infrastructure.gateway.GroupBuyNotifyService;
import com.vvd.infrastructure.redis.IRedisService;
import com.vvd.types.enums.NotifyTaskHTTPEnumVO;
import java.util.concurrent.TimeUnit;
import javax.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.redisson.api.RLock;
import org.springframework.stereotype.Service;

/**
 * @author hanjiazhi
 * @description 拼团交易外部通信端口实现（分布式锁防重 + HTTP/MQ 双通道路由）
 * @create 2026/11/30 14:12
 */
@Slf4j
@Service
public class TradePort implements ITradePort {

    @Resource
    private GroupBuyNotifyService groupBuyNotifyService;

    @Resource
    private IRedisService redisService;

    @Resource
    private EventPublisher publisher;

    /**
     * 抢占任务级分布式锁后，按 notifyType 分发至 HTTP 网关或 RabbitMQ 发送器
     *
     * @param notifyTask 回调通知任务实体
     * @return success(成功)、error(发送异常需重试)、null(未抢到锁跳过)
     */
    @Override
    public String groupBuyNotify(NotifyTaskEntity notifyTask) throws Exception {
        RLock lock = redisService.getLock(notifyTask.lockKey());
        try {
            // 多实例部署下可能同时扫描到同一条回调任务，先抢占分布式锁避免重复通知（不设固定过期时间，由看门狗自动续期）
            if (lock.tryLock(3, TimeUnit.SECONDS)) {
                try {
                    // 通道一：HTTP 回调
                    if (NotifyTypeEnumVO.HTTP.getCode().equals(notifyTask.getNotifyType())) {
                        // 无有效回调地址时直接视为成功，避免无效任务反复重试
                        if (StringUtils.isBlank(notifyTask.getNotifyUrl()) || "暂无".equals(
                            notifyTask.getNotifyUrl())) {
                            return NotifyTaskHTTPEnumVO.SUCCESS.getCode();
                        }
                        return groupBuyNotifyService.groupBuyNotify(
                            notifyTask.getNotifyUrl(), notifyTask.getParameterJson());
                    }

                    // 通道二：RabbitMQ 消息通知
                    if (NotifyTypeEnumVO.MQ.getCode().equals(notifyTask.getNotifyType())) {
                        publisher.publish(notifyTask.getNotifyMQ(), notifyTask.getParameterJson());
                        return NotifyTaskHTTPEnumVO.SUCCESS.getCode();
                    }

                    log.warn("未知的回调通知类型 uuid:{} notifyType:{}", notifyTask.getUuid(),
                        notifyTask.getNotifyType());
                    return NotifyTaskHTTPEnumVO.ERROR.getCode();
                } catch (Exception e) {
                    // HTTP 超时或 MQ 异常时返回 ERROR，驱动 TradeTaskService 累加通知次数并进入重试状态
                    log.error("执行回调通知失败 uuid:{} teamId:{}", notifyTask.getUuid(), notifyTask.getTeamId(), e);
                    return NotifyTaskHTTPEnumVO.ERROR.getCode();
                } finally {
                    if (lock.isLocked() && lock.isHeldByCurrentThread()) {
                        lock.unlock();
                    }
                }
            }
            // 未抢到锁说明其他实例正在执行该任务，返回 NULL 跳过状态更新
            return NotifyTaskHTTPEnumVO.NULL.getCode();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return NotifyTaskHTTPEnumVO.NULL.getCode();
        }
    }

}
