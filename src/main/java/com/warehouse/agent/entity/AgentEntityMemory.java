package com.warehouse.agent.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class AgentEntityMemory {
    private Long id; // 实体记忆主键 ID
    private Long conversationId; // 所属会话 ID
    private Long userId; // 所属用户 ID
    private String entityType; // 实体类型，例如商品、仓库、客户、供应商或库位
    private String entityKey; // 实体唯一标识，优先使用 ID、编码或名称
    private String entityName; // 实体展示名称
    private String sourceIntent; // 提取该实体时对应的 Agent 意图
    private String metadataJson; // 实体关联的补充元数据 JSON
    private LocalDateTime lastMentionTime; // 最近一次被提及的时间
    private LocalDateTime createTime; // 记录创建时间
    private LocalDateTime updateTime; // 记录更新时间
}
