package com.warehouse.notification;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Data
public class NotificationMessage {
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
    private String routingKey;
    private List<String> roles = List.of();
    private String createdAt = LocalDateTime.now().toString();

    public String idempotentKey() {
        String role = roles == null || roles.isEmpty() ? "ALL" : roles.get(0);
        return id + ":" + role;
    }
}
