package com.vvd.trigger.listener;

import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.ExchangeTypes;
import org.springframework.amqp.rabbit.annotation.Exchange;
import org.springframework.amqp.rabbit.annotation.Queue;
import org.springframework.amqp.rabbit.annotation.QueueBinding;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * @author hanjiazhi
 * @description 拼团成团 MQ 消息监听器（消费 topic.team_success 主题消息）
 * @create 2026/11/30 14:37
 */
@Slf4j
@Component
public class TeamSuccessTopicListener {

    /**
     * 监听并消费成团通知队列消息
     *
     * @param message 成团回调载荷 JSON 字符串
     */
    @RabbitListener(
        bindings = @QueueBinding(
            value = @Queue(value = "${spring.rabbitmq.config.producer.topic_team_success.queue}"),
            exchange = @Exchange(value = "${spring.rabbitmq.config.producer.exchange}", type = ExchangeTypes.TOPIC),
            key = "${spring.rabbitmq.config.producer.topic_team_success.routing_key}"
        )
    )
    public void listener(String message) {
        log.info("接收拼团成团MQ消息:{}", message);
    }

}
