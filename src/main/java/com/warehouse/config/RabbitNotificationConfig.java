package com.warehouse.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

@Configuration
public class RabbitNotificationConfig {

    private static final Logger log = LoggerFactory.getLogger(RabbitNotificationConfig.class);

    /*
     * WMS 业务通知使用一个持久化 DirectExchange，按角色拆分队列。
     * 生产者会把同一业务事件拆成多条角色消息，分别投递到对应 routing key。
     * 这样仓库专员、采购专员、销售专员、管理员之间互不抢消息，也便于后续单独扩展消费逻辑。
     */
    public static final String NOTIFICATION_EXCHANGE = "wms.notification.exchange";
    public static final String ADMIN_QUEUE = "wms.notification.admin.queue";
    public static final String WAREHOUSE_QUEUE = "wms.notification.warehouse.queue";
    public static final String PURCHASING_QUEUE = "wms.notification.purchasing.queue";
    public static final String SALES_QUEUE = "wms.notification.sales.queue";
    public static final String ADMIN_ROUTING_KEY = "wms.notification.role.admin";
    public static final String WAREHOUSE_ROUTING_KEY = "wms.notification.role.warehouse";
    public static final String PURCHASING_ROUTING_KEY = "wms.notification.role.purchasing";
    public static final String SALES_ROUTING_KEY = "wms.notification.role.sales";

    @Bean
    public DirectExchange notificationExchange() {
        return new DirectExchange(NOTIFICATION_EXCHANGE, true, false);
    }

    @Bean
    public Queue adminNotificationQueue() {
        return new Queue(ADMIN_QUEUE, true);
    }

    @Bean
    public Queue warehouseNotificationQueue() {
        return new Queue(WAREHOUSE_QUEUE, true);
    }

    @Bean
    public Queue purchasingNotificationQueue() {
        return new Queue(PURCHASING_QUEUE, true);
    }

    @Bean
    public Queue salesNotificationQueue() {
        return new Queue(SALES_QUEUE, true);
    }

    @Bean
    public Binding adminNotificationBinding(Queue adminNotificationQueue, DirectExchange notificationExchange) {
        return BindingBuilder.bind(adminNotificationQueue)
                .to(notificationExchange)
                .with(ADMIN_ROUTING_KEY);
    }

    @Bean
    public Binding warehouseNotificationBinding(Queue warehouseNotificationQueue, DirectExchange notificationExchange) {
        return BindingBuilder.bind(warehouseNotificationQueue)
                .to(notificationExchange)
                .with(WAREHOUSE_ROUTING_KEY);
    }

    @Bean
    public Binding purchasingNotificationBinding(Queue purchasingNotificationQueue, DirectExchange notificationExchange) {
        return BindingBuilder.bind(purchasingNotificationQueue)
                .to(notificationExchange)
                .with(PURCHASING_ROUTING_KEY);
    }

    @Bean
    public Binding salesNotificationBinding(Queue salesNotificationQueue, DirectExchange notificationExchange) {
        return BindingBuilder.bind(salesNotificationQueue)
                .to(notificationExchange)
                .with(SALES_ROUTING_KEY);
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
        /*
         * mandatory=true 时，如果 routing key 没有匹配到队列，消息会被 broker 退回。
         * 这里记录退回原因，避免“接口成功但通知没有到队列”时没有排查线索。
         */
        template.setReturnsCallback(returned -> {
            log.warn("RabbitMQ notification returned. exchange={}, routingKey={}, replyText={}",
                    returned.getExchange(), returned.getRoutingKey(), returned.getReplyText());
        });
        template.setConfirmCallback((correlationData, ack, cause) -> {
            if (!ack) {
                log.warn("RabbitMQ notification publish not confirmed. cause={}", cause);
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
        factory.setDefaultRequeueRejected(false);
        factory.setPrefetchCount(10);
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
