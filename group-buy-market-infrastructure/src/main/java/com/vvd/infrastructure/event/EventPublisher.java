package com.vvd.infrastructure.event;

import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * @author hanjiazhi
 * @description RabbitMQ 事件发布器（向统一 Topic 交换机发送持久化消息）
 * @create 2026/11/30 14:12
 */
@Slf4j
@Component
public class EventPublisher {

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Value("${spring.rabbitmq.config.producer.exchange}")
    private String exchangeName;

    /**
     * 发送持久化 MQ 消息到指定路由键
     *
     * @param routingKey 路由键（如 topic.team_success）
     * @param message    消息体 JSON 字符串
     */
    public void publish(String routingKey, String message) {
        try {
            rabbitTemplate.convertAndSend(exchangeName, routingKey, message, m -> {
                // 显式标记消息持久化，防止 RabbitMQ 节点重启丢失未消费消息
                m.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
                return m;
            });
            log.info("发送MQ消息成功 exchange:{} routingKey:{} message:{}", exchangeName, routingKey, message);
        } catch (Exception e) {
            log.error("发送MQ消息失败 exchange:{} routingKey:{} message:{}", exchangeName, routingKey, message, e);
            throw e;
        }
    }

}
