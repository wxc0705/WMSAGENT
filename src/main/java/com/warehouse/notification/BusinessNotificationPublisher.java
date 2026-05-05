package com.warehouse.notification;

import com.warehouse.common.RoleNormalizer;
import com.warehouse.config.RabbitNotificationConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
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
         * RabbitMQ notification must be sent after the database transaction commits.
         * Otherwise the frontend may receive a "done" event while the business data is rolled back.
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
            log.warn("Notification executor rejected task, publish synchronously. type={}, businessId={}",
                    message.getType(), message.getBusinessId(), ex);
            doPublish(message);
        }
    }

    private void doPublish(NotificationMessage message) {
        for (String role : targetRoles(message)) {
            NotificationMessage roleMessage = copyForRole(message, role);
            String routingKey = routingKey(roleMessage, role);
            if (routingKey == null) {
                log.warn("Unknown notification role ignored. role={}, type={}, businessId={}",
                        role, message.getType(), message.getBusinessId());
                continue;
            }

            String correlationId = roleMessage.idempotentKey();
            try {
                /*
                 * One message per role. Delivery mode is persistent, and messageId is also the
                 * database idempotent key used by the consumer.
                 */
                rabbitTemplate.convertAndSend(
                        RabbitNotificationConfig.NOTIFICATION_EXCHANGE,
                        routingKey,
                        roleMessage,
                        amqpMessage -> {
                            amqpMessage.getMessageProperties().setMessageId(correlationId);
                            amqpMessage.getMessageProperties().setCorrelationId(correlationId);
                            amqpMessage.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
                            return amqpMessage;
                        },
                        new CorrelationData(correlationId)
                );
            } catch (AmqpException ex) {
                log.warn("RabbitMQ notification publish failed. type={}, businessId={}, role={}",
                        message.getType(), message.getBusinessId(), role, ex);
            }
        }
    }

    private void prepare(NotificationMessage message) {
        if (message.getId() == null || message.getId().isBlank()) {
            message.setId(UUID.randomUUID().toString());
        }
        if (message.getCreatedAt() == null || message.getCreatedAt().isBlank()) {
            message.setCreatedAt(LocalDateTime.now().toString());
        }
        message.setRoles(RoleNormalizer.normalizeAll(message.getRoles()));
    }

    private List<String> targetRoles(NotificationMessage message) {
        if (message.getRoles() == null || message.getRoles().isEmpty()) {
            return List.of("Administrator", "Warehouse Staff", "Purchasing Staff", "Sales Staff");
        }
        return message.getRoles();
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
        copy.setRoute(routeForRole(source, role));
        copy.setRoutingKey(source.getRoutingKey());
        copy.setCreatedAt(source.getCreatedAt());
        copy.setRoles(List.of(RoleNormalizer.normalize(role)));
        return copy;
    }

    private String routingKey(NotificationMessage message, String role) {
        if (message.getRoutingKey() != null && !message.getRoutingKey().isBlank()) {
            return message.getRoutingKey();
        }
        String normalizedRole = RoleNormalizer.normalize(role);
        if (normalizedRole == null) {
            return null;
        }
        return switch (normalizedRole) {
            case "Administrator" -> adminRoutingKey(message.getType());
            case "Warehouse Staff" -> warehouseRoutingKey(message.getType());
            case "Purchasing Staff" -> purchaseRoutingKey(message.getType());
            case "Sales Staff" -> salesRoutingKey(message.getType());
            default -> null;
        };
    }

    private String routeForRole(NotificationMessage message, String role) {
        String normalizedRole = RoleNormalizer.normalize(role);
        if ("Warehouse Staff".equals(normalizedRole)) {
            return switch (message.getType()) {
                case "PURCHASE_APPROVED", "STOCK_IN_CREATED" -> "/stockInApproval";
                case "SALES_APPROVED", "STOCK_OUT_CREATED" -> "/stockOutApproval";
                case "TRANSFER_CREATED" -> "/inventoryTransfer";
                default -> message.getRoute();
            };
        }
        return message.getRoute();
    }

    private String adminRoutingKey(String type) {
        return switch (type) {
            case "PURCHASE_CREATED" -> "notice.admin.purchase.apply";
            case "SALES_CREATED" -> "notice.admin.sales.apply";
            case "TRANSFER_REQUESTED" -> "notice.admin.transfer.apply";
            case "STOCK_IN_CONFIRMED", "STOCK_OUT_CONFIRMED", "TRANSFER_FINISHED",
                 "OUT_OF_STOCK", "LOW_STOCK", "LOCKED_RISK" -> "notice.admin.stock.update";
            default -> "notice.admin.system.notice";
        };
    }

    private String warehouseRoutingKey(String type) {
        return switch (type) {
            case "PURCHASE_APPROVED", "STOCK_IN_CREATED" -> "notice.warehouse.purchase.inbound";
            case "SALES_APPROVED", "STOCK_OUT_CREATED" -> "notice.warehouse.sales.outbound";
            case "TRANSFER_CREATED" -> "notice.warehouse.transfer.apply";
            case "LOCKED_RISK" -> "notice.warehouse.stock.locked";
            default -> "notice.warehouse.system.notice";
        };
    }

    private String purchaseRoutingKey(String type) {
        return switch (type) {
            case "PURCHASE_APPROVED" -> "notice.purchase.approved";
            case "PURCHASE_REJECTED" -> "notice.purchase.rejected";
            case "STOCK_IN_CONFIRMED" -> "notice.purchase.inbound.success";
            case "LOW_STOCK", "OUT_OF_STOCK" -> "notice.purchase.stock.low";
            case "TRANSFER_FINISHED" -> "notice.purchase.stock.update";
            default -> "notice.purchase.system.notice";
        };
    }

    private String salesRoutingKey(String type) {
        return switch (type) {
            case "SALES_APPROVED" -> "notice.sale.approved";
            case "SALES_REJECTED" -> "notice.sale.rejected";
            case "STOCK_OUT_CONFIRMED" -> "notice.sale.outbound.success";
            case "STOCK_NOT_ENOUGH" -> "notice.sale.stock.not_enough";
            case "STOCK_IN_CONFIRMED", "TRANSFER_FINISHED" -> "notice.sale.stock.update";
            default -> "notice.sale.system.notice";
        };
    }
}
