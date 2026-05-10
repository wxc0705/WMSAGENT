package com.warehouse.agent.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class AgentTrace {
    private Long id; // Trace 主键 ID
    private Long conversationId; // 所属会话 ID
    private Long userId; // 发起请求的用户 ID
    private String role; // 发起请求时的用户角色
    private String originalQuestion; // 用户原始问题
    private String correctedQuestion; // 纠错后的有效问题
    private String route; // 初始路由结果，例如 general_chat、rag_chat 或 business_sql
    private String intent; // 最终回答意图或处理类型
    private String answer; // 本轮 Agent 最终回答
    private Boolean success; // 本轮执行是否成功
    private String errorMessage; // 执行失败时的错误信息
    private String modelName; // 使用的模型名称
    private LocalDateTime startTime; // Agent 执行开始时间
    private LocalDateTime endTime; // Agent 执行结束时间
    private Long durationMs; // 总耗时，单位毫秒
    private LocalDateTime createTime; // Trace 创建时间
    private LocalDateTime updateTime; // Trace 更新时间
}
