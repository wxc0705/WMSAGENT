package com.warehouse.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class BizNotification {
    private Long id;
    private String messageKey;
    private String bizType;
    private Long bizId;
    private String bizNo;
    private String title;
    private String content;
    private String level;
    private String route;
    private String targetRole;
    private Long targetUserId;
    private Integer isRead;
    private LocalDateTime createTime;
    private LocalDateTime readTime;
}
