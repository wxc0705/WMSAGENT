package com.warehouse.agent.tool;

/**
 * Agent 工具参数定义。
 * 用于声明工具接受的参数类型和约束。
 */
public record AgentToolParameter(
        String name,
        String type,
        String description,
        boolean required
) {

    public static AgentToolParameter required(String name, String type, String description) {
        return new AgentToolParameter(name, type, description, true);
    }

    public static AgentToolParameter optional(String name, String type, String description) {
        return new AgentToolParameter(name, type, description, false);
    }
}
