package com.warehouse.notification;

import com.rabbitmq.client.Channel;
import com.warehouse.common.RoleNormalizer;
import com.warehouse.config.RabbitNotificationConfig;
import com.warehouse.entity.BizNotification;
import com.warehouse.mapper.BizNotificationMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.List;

@Service
public class NotificationConsumer {

    private static final Logger log = LoggerFactory.getLogger(NotificationConsumer.class);

    private final NotificationWebSocketHandler webSocketHandler;
    private final BizNotificationMapper bizNotificationMapper;

    public NotificationConsumer(NotificationWebSocketHandler webSocketHandler,
                                BizNotificationMapper bizNotificationMapper) {
        this.webSocketHandler = webSocketHandler;
        this.bizNotificationMapper = bizNotificationMapper;
    }

    /**
     * Manual ACK flow:
     * 1. Insert the message into biz_notification with message_key.
     * 2. If INSERT IGNORE returns 0, this is a duplicate redelivery and is ACKed directly.
     * 3. Only after the database step succeeds do we push the realtime WebSocket notice.
     * 4. First failure is requeued once; repeated failure is rejected to the DLQ.
     */
    @RabbitListener(queues = {
            RabbitNotificationConfig.ADMIN_QUEUE,
            RabbitNotificationConfig.WAREHOUSE_QUEUE,
            RabbitNotificationConfig.PURCHASING_QUEUE,
            RabbitNotificationConfig.SALES_QUEUE
    })
    public void consume(NotificationMessage message, Message amqpMessage, Channel channel) throws IOException {
        long deliveryTag = amqpMessage.getMessageProperties().getDeliveryTag();
        try {
            String targetRole = resolveTargetRole(message);
            BizNotification notification = toNotification(message, targetRole);
            int inserted = bizNotificationMapper.insertIgnore(notification);

            if (inserted > 0) {
                webSocketHandler.sendToRoles(message);
            } else {
                log.info("Duplicate RabbitMQ notification ignored. messageKey={}", notification.getMessageKey());
            }
            channel.basicAck(deliveryTag, false);
        } catch (Exception ex) {
            boolean redelivered = amqpMessage.getMessageProperties().isRedelivered();
            log.warn("RabbitMQ notification consume failed. redelivered={}, messageId={}",
                    redelivered, amqpMessage.getMessageProperties().getMessageId(), ex);
            if (redelivered) {
                channel.basicReject(deliveryTag, false);
            } else {
                channel.basicNack(deliveryTag, false, true);
            }
        }
    }

    private BizNotification toNotification(NotificationMessage message, String targetRole) {
        BizNotification notification = new BizNotification();
        notification.setMessageKey(message.idempotentKey());
        notification.setBizType(message.getBusinessType() == null ? message.getType() : message.getBusinessType());
        notification.setBizId(message.getBusinessId());
        notification.setBizNo(message.getBusinessNo());
        notification.setTitle(message.getTitle());
        notification.setContent(message.getContent());
        notification.setLevel(message.getLevel());
        notification.setRoute(message.getRoute());
        notification.setTargetRole(targetRole);
        notification.setIsRead(0);
        return notification;
    }

    private String resolveTargetRole(NotificationMessage message) {
        List<String> roles = RoleNormalizer.normalizeAll(message.getRoles());
        return roles.isEmpty() ? null : roles.get(0);
    }
}
