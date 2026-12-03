package com.vvd.trigger.listener;

import com.alibaba.fastjson.JSON;
import com.vvd.domain.trade.model.valobj.TeamRefundSuccess;
import com.vvd.domain.trade.service.ITradeRefundOrderService;
import javax.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.ExchangeTypes;
import org.springframework.amqp.rabbit.annotation.Exchange;
import org.springframework.amqp.rabbit.annotation.Queue;
import org.springframework.amqp.rabbit.annotation.QueueBinding;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * @author hanjiazhi
 * @description 拼团退单成功 MQ 监听器（消费 topic.team_refund 消息并异步恢复拼团队伍锁单库存）
 * @create 2026/12/03 14:48
 */
@Slf4j
@Component
public class RefundSuccessTopicListener {

    @Resource
    private ITradeRefundOrderService tradeRefundOrderService;

    /**
     * 监听并消费退单成功消息，按退单类型分发恢复锁单库存策略（异常时抛出触发 MQ 重试）
     *
     * @param message 退单成功载荷 JSON 字符串
     */
    @RabbitListener(
        bindings = @QueueBinding(
            value = @Queue(value = "${spring.rabbitmq.config.producer.topic_team_refund.queue}"),
            exchange = @Exchange(value = "${spring.rabbitmq.config.producer.exchange}", type = ExchangeTypes.TOPIC),
            key = "${spring.rabbitmq.config.producer.topic_team_refund.routing_key}"
        )
    )
    public void listener(String message) {
        log.info("接收消息（退单成功）- 恢复拼团队伍锁单量:{}", message);
        TeamRefundSuccess teamRefundSuccess = JSON.parseObject(message, TeamRefundSuccess.class);
        if (null == teamRefundSuccess) {
            log.warn("退单成功消息反序列化为空，忽略消息:{}", message);
            return;
        }
        try {
            tradeRefundOrderService.restoreTeamLockStock(teamRefundSuccess);
        } catch (Exception e) {
            log.error("接收消息（退单成功）- 恢复拼团队伍锁单量失败:{}", message, e);
            // 向上抛出异常让 RabbitMQ 重试投递；底层按 orderId 做了防重锁，重试不会重复恢复库存
            throw new RuntimeException(e);
        }
    }

}
