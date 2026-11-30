package com.vvd.trigger.job;

import com.alibaba.fastjson.JSON;
import com.vvd.domain.trade.service.ITradeTaskService;
import java.util.Map;
import javax.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * @author hanjiazhi
 * @description 拼团回调通知定时补偿任务（兜底扫描未完成或待重试的 notify_task 记录）
 * @create 2026/11/30 14:37
 */
@Slf4j
@Service
public class GroupBuyNotifyJob {

    @Resource
    private ITradeTaskService tradeTaskService;

    /**
     * 每 15 秒执行一次未完成回调任务补偿扫描
     */
    @Scheduled(cron = "0/15 * * * * ?")
    public void exec() {
        try {
            Map<String, Integer> result = tradeTaskService.execNotifyJob();
            log.info("定时任务，回调通知拼团完结任务 result:{}", JSON.toJSONString(result));
        } catch (Exception e) {
            log.error("定时任务，回调通知拼团完结任务失败", e);
        }
    }

}
