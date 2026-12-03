package com.vvd.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author hanjiazhi
 * @description RabbitMQ 交换机与队列绑定配置（声明拼团成团/退单主题消息拓扑）
 * @create 2026/11/30 10:45
 */
@Configuration
public class RabbitMQConfig {

    @Value("${spring.rabbitmq.config.producer.exchange}")
    private String exchangeName;

    /**
     * 声明持久化 Topic 交换机，统一路由拼团业务事件
     *
     * @return TopicExchange 实例
     */
    @Bean
    public TopicExchange topicExchange() {
        return new TopicExchange(exchangeName, true, false);
    }

    /**
     * 声明成团通知队列（持久化）
     *
     * @param queue 队列名称
     * @return Queue 实例
     */
    @Bean
    public Queue teamSuccessQueue(
        @Value("${spring.rabbitmq.config.producer.topic_team_success.queue}") String queue) {
        return new Queue(queue, true);
    }

    /**
     * 将成团通知队列按 routing_key 绑定到 Topic 交换机
     *
     * @param teamSuccessQueue 成团通知队列
     * @param routingKey       路由键
     * @return Binding 实例
     */
    @Bean
    public Binding topicTeamSuccessBinding(
        @Qualifier("teamSuccessQueue") Queue teamSuccessQueue,
        @Value("${spring.rabbitmq.config.producer.topic_team_success.routing_key}") String routingKey) {
        return BindingBuilder.bind(teamSuccessQueue)
            .to(topicExchange())
            .with(routingKey);
    }

    /**
     * 声明退单通知队列（持久化）
     *
     * @param queue 退单队列名称
     * @return Queue 实例
     */
    @Bean
    public Queue teamRefundQueue(
        @Value("${spring.rabbitmq.config.producer.topic_team_refund.queue}") String queue) {
        return new Queue(queue, true);
    }

    /**
     * 将退单通知队列按 topic.team_refund 路由键绑定到 Topic 交换机
     *
     * @param teamRefundQueue 退单通知队列
     * @param routingKey      退单路由键
     * @return Binding 实例
     */
    @Bean
    public Binding topicTeamRefundBinding(
        @Qualifier("teamRefundQueue") Queue teamRefundQueue,
        @Value("${spring.rabbitmq.config.producer.topic_team_refund.routing_key}") String routingKey) {
        return BindingBuilder.bind(teamRefundQueue)
            .to(topicExchange())
            .with(routingKey);
    }

}
