package com.warehouse.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

@Configuration
public class RabbitNotificationConfig {

    private static final Logger log = LoggerFactory.getLogger(RabbitNotificationConfig.class);

    /**
     * WMS notification topology:
     * 1. Business code publishes one event to a topic exchange.
     * 2. Routing keys follow: notice.{role}.{business}.{action}.
     * 3. Consumers use manual ACK. A failed message is rejected into the DLQ instead of being lost.
     * 4. The consumer writes a notification record first, using message_key for idempotency.
     */
    public static final String NOTIFICATION_EXCHANGE = "wms.business.exchange";
    public static final String NOTIFICATION_DLX = "wms.business.notice.dlx";

    public static final String ADMIN_QUEUE = "wms.admin.notice.queue";
    public static final String WAREHOUSE_QUEUE = "wms.warehouse.notice.queue";
    public static final String PURCHASING_QUEUE = "wms.purchase.notice.queue";
    public static final String SALES_QUEUE = "wms.sale.notice.queue";
    public static final String DEAD_QUEUE = "wms.notice.dead.queue";

    public static final String ADMIN_ROUTING_PATTERN = "notice.admin.#";
    public static final String WAREHOUSE_ROUTING_PATTERN = "notice.warehouse.#";
    public static final String PURCHASING_ROUTING_PATTERN = "notice.purchase.#";
    public static final String SALES_ROUTING_PATTERN = "notice.sale.#";
    public static final String DEAD_ROUTING_KEY = "notice.dead";

    @Bean
    public TopicExchange notificationExchange() {
        return new TopicExchange(NOTIFICATION_EXCHANGE, true, false);
    }

    @Bean
    public DirectExchange notificationDeadLetterExchange() {
        return new DirectExchange(NOTIFICATION_DLX, true, false);
    }

    @Bean
    public Queue adminNotificationQueue() {
        return durableNotificationQueue(ADMIN_QUEUE);
    }

    @Bean
    public Queue warehouseNotificationQueue() {
        return durableNotificationQueue(WAREHOUSE_QUEUE);
    }

    @Bean
    public Queue purchasingNotificationQueue() {
        return durableNotificationQueue(PURCHASING_QUEUE);
    }

    @Bean
    public Queue salesNotificationQueue() {
        return durableNotificationQueue(SALES_QUEUE);
    }

    @Bean
    public Queue notificationDeadQueue() {
        return QueueBuilder.durable(DEAD_QUEUE).build();
    }

    private Queue durableNotificationQueue(String queueName) {
        return QueueBuilder.durable(queueName)
                .withArgument("x-dead-letter-exchange", NOTIFICATION_DLX)
                .withArgument("x-dead-letter-routing-key", DEAD_ROUTING_KEY)
                .build();
    }

    @Bean
    public Binding adminNotificationBinding(Queue adminNotificationQueue, TopicExchange notificationExchange) {
        return BindingBuilder.bind(adminNotificationQueue).to(notificationExchange).with(ADMIN_ROUTING_PATTERN);
    }

    @Bean
    public Binding warehouseNotificationBinding(Queue warehouseNotificationQueue, TopicExchange notificationExchange) {
        return BindingBuilder.bind(warehouseNotificationQueue).to(notificationExchange).with(WAREHOUSE_ROUTING_PATTERN);
    }

    @Bean
    public Binding purchasingNotificationBinding(Queue purchasingNotificationQueue, TopicExchange notificationExchange) {
        return BindingBuilder.bind(purchasingNotificationQueue).to(notificationExchange).with(PURCHASING_ROUTING_PATTERN);
    }

    @Bean
    public Binding salesNotificationBinding(Queue salesNotificationQueue, TopicExchange notificationExchange) {
        return BindingBuilder.bind(salesNotificationQueue).to(notificationExchange).with(SALES_ROUTING_PATTERN);
    }

    @Bean
    public Binding notificationDeadBinding(Queue notificationDeadQueue, DirectExchange notificationDeadLetterExchange) {
        return BindingBuilder.bind(notificationDeadQueue)
                .to(notificationDeadLetterExchange)
                .with(DEAD_ROUTING_KEY);
    }

    @Bean
    public MessageConverter rabbitMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory, MessageConverter rabbitMessageConverter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(rabbitMessageConverter);
        template.setMandatory(true);

        // mandatory=true makes unroutable messages return to the producer, so routing mistakes are visible.
        template.setReturnsCallback(returned -> log.warn(
                "RabbitMQ notification returned. exchange={}, routingKey={}, replyText={}",
                returned.getExchange(), returned.getRoutingKey(), returned.getReplyText()));

        // Publisher confirm tells us whether the broker accepted the message.
        template.setConfirmCallback((correlationData, ack, cause) -> {
            if (!ack) {
                log.warn("RabbitMQ notification publish not confirmed. correlation={}, cause={}",
                        correlationData == null ? null : correlationData.getId(), cause);
            }
        });
        return template;
    }

    @Bean
    public SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            ConnectionFactory connectionFactory,
            MessageConverter rabbitMessageConverter) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setMessageConverter(rabbitMessageConverter);
        factory.setMissingQueuesFatal(false);
        factory.setAcknowledgeMode(AcknowledgeMode.MANUAL);
        factory.setDefaultRequeueRejected(false);
        factory.setPrefetchCount(5);
        return factory;
    }

    @Bean
    public Executor notificationExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(200);
        executor.setThreadNamePrefix("wms-notification-");
        executor.initialize();
        return executor;
    }
}
