package com.warehouse.notification;

import com.warehouse.common.RoleNormalizer;
import com.warehouse.config.RabbitNotificationConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.UUID;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

@Service
public class BusinessNotificationPublisher {

    private static final Logger log = LoggerFactory.getLogger(BusinessNotificationPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final Executor notificationExecutor;


    public BusinessNotificationPublisher(RabbitTemplate rabbitTemplate,
                                         @Qualifier("notificationExecutor") Executor notificationExecutor) {
        this.rabbitTemplate = rabbitTemplate;
        this.notificationExecutor = notificationExecutor;
    }

    public void publishAfterCommit(NotificationMessage message) {
        /*
         * 业务通知必须等数据库事务提交后再发。
         * 否则库存、单据状态回滚了，前端却已经收到“已完成”的实时通知，会造成业务状态不一致。
         */
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    publish(message);
                }
            });
            return;
        }
        publish(message);
    }

    private void publish(NotificationMessage message) {
        prepare(message);
        try {
            notificationExecutor.execute(() -> doPublish(message));
        } catch (RejectedExecutionException ex) {
            log.warn("RabbitMQ notification task rejected, publish synchronously. type={}, businessId={}",
                    message.getType(), message.getBusinessId(), ex);
            doPublish(message);
        }
    }

    private void doPublish(NotificationMessage message) {
        for (String role : targetRoles(message)) {
            NotificationMessage roleMessage = copyForRole(message, role);
            String routingKey = routingKey(role);
            if (routingKey == null) {
                log.warn("Unknown notification role ignored. role={}, type={}, businessId={}",
                        role, message.getType(), message.getBusinessId());
                continue;
            }
            try {
                /*
                 * 每个角色一条消息、一条 routing key。
                 * 这样 RabbitMQ 的队列语义和前端权限角色一致，排查时也能直接看对应角色队列。
                 */
                rabbitTemplate.convertAndSend(
                        RabbitNotificationConfig.NOTIFICATION_EXCHANGE,
                        routingKey,
                        roleMessage
                );
            } catch (AmqpException ex) {
                log.warn("RabbitMQ notification publish failed, business continues. type={}, businessId={}, role={}",
                        message.getType(), message.getBusinessId(), role, ex);
            }
        }
    }

    private void prepare(NotificationMessage message) {
        if (message.getId() == null || message.getId().isBlank()) {
            message.setId(UUID.randomUUID().toString());
        }
        if (message.getCreatedAt() == null) {
            message.setCreatedAt(java.time.LocalDateTime.now().toString());
        }
        message.setRoles(RoleNormalizer.normalizeAll(message.getRoles()));
    }

    private List<String> targetRoles(NotificationMessage message) {
        if (message.getRoles() == null || message.getRoles().isEmpty()) {
            return List.of("Administrator", "Warehouse Staff", "Purchasing Staff", "Sales Staff");
        }
        return message.getRoles();
    }

    private String routingKey(String role) {
        String normalizedRole = RoleNormalizer.normalize(role);
        if (normalizedRole == null) {
            return null;
        }
        return switch (normalizedRole) {
            case "Administrator" -> RabbitNotificationConfig.ADMIN_ROUTING_KEY;
            case "Warehouse Staff" -> RabbitNotificationConfig.WAREHOUSE_ROUTING_KEY;
            case "Purchasing Staff" -> RabbitNotificationConfig.PURCHASING_ROUTING_KEY;
            case "Sales Staff" -> RabbitNotificationConfig.SALES_ROUTING_KEY;
            default -> null;
        };
    }

    private NotificationMessage copyForRole(NotificationMessage source, String role) {
        NotificationMessage copy = new NotificationMessage();
        copy.setId(source.getId());
        copy.setType(source.getType());
        copy.setTitle(source.getTitle());
        copy.setContent(source.getContent());
        copy.setLevel(source.getLevel());
        copy.setBusinessType(source.getBusinessType());
        copy.setBusinessId(source.getBusinessId());
        copy.setBusinessNo(source.getBusinessNo());
        copy.setWarehouseId(source.getWarehouseId());
        copy.setRoute(source.getRoute());
        copy.setCreatedAt(source.getCreatedAt());
        copy.setRoles(List.of(role));
        return copy;
    }
}
