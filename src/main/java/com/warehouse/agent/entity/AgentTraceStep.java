package com.warehouse.agent.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class AgentTraceStep {
    private Long id; // Trace 步骤主键 ID
    private Long traceId; // 所属 Trace ID
    private Integer stepNo; // 本轮 Trace 中的步骤序号
    private String stepType; // 步骤类型，例如路由、检索、工具调用或最终回答
    private String thought; // ReAct 阶段模型输出的思考内容
    private String actionType; // 动作类型，例如 ROUTE、RAG、TOOL、SQL 或 FINAL
    private String actionName; // 动作名称，例如工具名或路由名
    private String actionArguments; // 动作参数 JSON
    private String observation; // 工具、SQL、检索或模型步骤的观察结果
    private String sqlText; // 本步骤执行的只读 SQL
    private String dataJson; // 本步骤返回的数据 JSON
    private Integer rowCount; // 本步骤返回的数据行数
    private Boolean success; // 本步骤是否执行成功
    private String errorMessage; // 本步骤失败时的错误信息
    private Long durationMs; // 本步骤耗时，单位毫秒
    private LocalDateTime createTime; // 步骤创建时间
}
