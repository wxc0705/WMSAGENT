package com.warehouse.notification;

import lombok.Data;

import java.util.List;
import java.util.UUID;

@Data
public class NotificationMessage {
    // 业务通知消息体：RabbitMQ 队列和 WebSocket 前端共用同一个结构。
    private String id = UUID.randomUUID().toString();
    private String type;
    private String title;
    private String content;
    private String level = "success";
    private String businessType;
    private Long businessId;
    private String businessNo;
    private Long warehouseId;
    private String route;
    private List<String> roles = List.of();
    private String createdAt = java.time.LocalDateTime.now().toString();
}
