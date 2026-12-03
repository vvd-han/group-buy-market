package com.vvd.trigger.job;

import com.vvd.domain.activity.model.entity.UserGroupBuyOrderDetailEntity;
import com.vvd.domain.trade.model.entity.TradeRefundCommandEntity;
import com.vvd.domain.trade.service.ITradeRefundOrderService;
import java.util.List;
import java.util.concurrent.TimeUnit;
import javax.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * @author hanjiazhi
 * @description 超时未支付拼团订单自动退单定时任务（带 Redisson 分布式锁防多实例并发扫描）
 * @create 2026/12/03 15:06
 */
@Slf4j
@Service
public class TimeoutRefundJob {

    @Resource
    private ITradeRefundOrderService tradeRefundOrderService;

    @Resource
    private RedissonClient redissonClient;

    /**
     * 每分钟扫描一次超时未支付拼单并自动触发退单（单批最多 10 条）
     */
    @Scheduled(cron = "0 */1 * * * ?")
    public void exec() {
        // 多实例部署防并发：先抢占任务级分布式锁，没抢到直接跳过本轮
        RLock lock = redissonClient.getLock("group_buy_market_timeout_refund_job_exec");
        try {
            boolean isLocked = lock.tryLock(3, 60, TimeUnit.SECONDS);
            if (!isLocked) {
                log.info("超时退单定时任务，获取锁失败，跳过本次执行");
                return;
            }

            log.info("超时退单定时任务开始执行");
            List<UserGroupBuyOrderDetailEntity> timeoutOrderList =
                tradeRefundOrderService.queryTimeoutUnpaidOrderList();
            if (null == timeoutOrderList || timeoutOrderList.isEmpty()) {
                log.info("超时退单定时任务，未发现超时未支付订单");
                return;
            }

            log.info("超时退单定时任务，发现超时未支付订单数量：{}", timeoutOrderList.size());
            int successCount = 0;
            int failCount = 0;

            // 单条隔离异常，避免个别异常订单阻塞整批超时退单
            for (UserGroupBuyOrderDetailEntity orderDetail : timeoutOrderList) {
                try {
                    TradeRefundCommandEntity refundCommand = TradeRefundCommandEntity.builder()
                        .userId(orderDetail.getUserId())
                        .outTradeNo(orderDetail.getOutTradeNo())
                        .source(orderDetail.getSource())
                        .channel(orderDetail.getChannel())
                        .build();
                    tradeRefundOrderService.refundOrder(refundCommand);
                    successCount++;
                    log.info("超时订单退单成功 userId:{} outTradeNo:{}",
                        orderDetail.getUserId(), orderDetail.getOutTradeNo());
                } catch (Exception e) {
                    failCount++;
                    log.error("超时订单退单失败 userId:{} outTradeNo:{}",
                        orderDetail.getUserId(), orderDetail.getOutTradeNo(), e);
                }
            }

            log.info("超时退单定时任务执行完成，成功：{}，失败：{}", successCount, failCount);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("超时退单定时任务获取锁被中断", e);
        } catch (Exception e) {
            log.error("超时退单定时任务执行异常", e);
        } finally {
            if (lock.isLocked() && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

}
