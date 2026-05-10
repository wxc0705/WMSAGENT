package com.warehouse.agent.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class AgentMessage {
    private Long id; // 消息主键 ID
    private Long conversationId; // 所属会话 ID
    private Long userId; // 消息所属用户 ID
    private String role; // 消息角色，例如 user 或 assistant
    private String content; // 消息正文内容
    private String messageType; // 消息类型，例如普通文本、错误或业务意图
    private LocalDateTime createTime; // 消息创建时间
}
