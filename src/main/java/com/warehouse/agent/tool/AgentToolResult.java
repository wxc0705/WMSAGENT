package com.warehouse.agent.tool;

import java.util.List;
import java.util.Map;

/**
 * Agent 工具执行结果。
 * answer 用于前端展示，data/sql/toolChain 用于调试、后续审计和功能扩展。
 */
public record AgentToolResult(String toolName,
                              String category,
                              boolean success,
                              String summary,
                              String answer,
                              Object data,
                              String sql,
                              int rowCount,
                              List<String> toolChain,
                              List<String> evidence,
                              List<String> warnings,
                              List<String> nextActions) {

    public static AgentToolResult of(String toolName,
                                     String category,
                                     String answer,
                                     Object data,
                                     String sql,
                                     int rowCount) {
        return new AgentToolResult(
                toolName,
                category,
                true,
                answer,
                answer,
                data == null ? Map.of() : data,
                sql,
                rowCount,
                List.of(toolName),
                List.of(),
                List.of(),
                List.of()
        );
    }

    public static AgentToolResult structured(String toolName,
                                             String category,
                                             boolean success,
                                             String summary,
                                             String answer,
                                             Object data,
                                             String sql,
                                             int rowCount,
                                             List<String> toolChain,
                                             List<String> evidence,
                                             List<String> warnings,
                                             List<String> nextActions) {
        return new AgentToolResult(
                toolName,
                category,
                success,
                summary == null || summary.isBlank() ? answer : summary,
                answer,
                data == null ? Map.of() : data,
                sql,
                rowCount,
                toolChain == null || toolChain.isEmpty() ? List.of(toolName) : toolChain,
                evidence == null ? List.of() : evidence,
                warnings == null ? List.of() : warnings,
                nextActions == null ? List.of() : nextActions
        );
    }
}
