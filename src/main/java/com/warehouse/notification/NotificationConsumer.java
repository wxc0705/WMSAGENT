package com.warehouse.notification;

import com.warehouse.config.RabbitNotificationConfig;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;

@Service
public class NotificationConsumer {

    private final NotificationWebSocketHandler webSocketHandler;

    public NotificationConsumer(NotificationWebSocketHandler webSocketHandler) {
        this.webSocketHandler = webSocketHandler;
    }

    /*
     * 四个角色队列共用同一个消费方法。
     * 消息在发布阶段已经被拆成单角色消息，这里只负责把队列消息转给当前在线的 WebSocket 用户。
     */
    @RabbitListener(queues = {
            RabbitNotificationConfig.ADMIN_QUEUE,
            RabbitNotificationConfig.WAREHOUSE_QUEUE,
            RabbitNotificationConfig.PURCHASING_QUEUE,
            RabbitNotificationConfig.SALES_QUEUE
    })
    public void consume(NotificationMessage message) {
        webSocketHandler.sendToRoles(message);
    }
}
