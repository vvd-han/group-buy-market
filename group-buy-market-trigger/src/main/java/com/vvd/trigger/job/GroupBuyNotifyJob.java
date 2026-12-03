package com.vvd.trigger.job;

import com.alibaba.fastjson.JSON;
import com.vvd.domain.trade.service.ITradeTaskService;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import javax.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * @author hanjiazhi
 * @description 拼团回调通知定时补偿任务（带 Redisson 分布式锁防多实例并发扫描）
 * @create 2026/11/30 14:37
 */
@Slf4j
@Service
public class GroupBuyNotifyJob {

    @Resource
    private ITradeTaskService tradeTaskService;

    @Resource
    private RedissonClient redissonClient;

    /**
     * 每 15 秒执行一次未完成回调任务补偿扫描
     */
    @Scheduled(cron = "0/15 * * * * ?")
    public void exec() {
        // 多实例部署防并发：先抢占任务级分布式锁，没抢到直接跳过本轮
        RLock lock = redissonClient.getLock("group_buy_market_notify_job_exec");
        try {
            boolean isLocked = lock.tryLock(3, 60, TimeUnit.SECONDS);
            if (!isLocked) {
                log.info("定时任务，回调通知获取锁失败，跳过本次执行");
                return;
            }

            Map<String, Integer> result = tradeTaskService.execNotifyJob();
            log.info("定时任务，回调通知拼团完结任务 result:{}", JSON.toJSONString(result));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("定时任务，回调通知获取锁被中断", e);
        } catch (Exception e) {
            log.error("定时任务，回调通知拼团完结任务失败", e);
        } finally {
            if (lock.isLocked() && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

}
