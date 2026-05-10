package com.warehouse.agent.entity;

import lombok.Data;

import java.time.LocalDateTime;
/**
 * 会话实体类
 */
@Data
public class AgentConversation {
    private Long id; // 会话主键 ID
    private Long userId; // 会话所属用户 ID
    private String title; // 会话标题
    private String summary; // 会话滚动摘要，用于长对话上下文压缩
    private LocalDateTime createTime; // 会话创建时间
    private LocalDateTime updateTime; // 会话最近更新时间
}
