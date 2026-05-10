package com.warehouse.agent.tool;

import java.util.List;

/**
 * Agent 工具 Schema。
 * 描述工具的名称、用途和参数，供 LLM 进行 function calling。
 * 兼容 OpenAI / Anthropic / LangChain 等主流 Agent 框架的工具描述格式。
 */
public record AgentToolSchema(
        String name,
        String description,
        List<AgentToolParameter> parameters
) {

    public static AgentToolSchema of(String name, String description, List<AgentToolParameter> parameters) {
        return new AgentToolSchema(name, description, parameters == null ? List.of() : parameters);
    }

    public String toPromptFormat() {
        StringBuilder sb = new StringBuilder();
        sb.append("- **").append(name).append("**: ").append(description).append("\n");
        if (!parameters.isEmpty()) {
            sb.append("  参数:\n");
            for (AgentToolParameter param : parameters) {
                sb.append("    - ").append(param.name())
                        .append(" (").append(param.type())
                        .append(")").append(param.required() ? " [必填]" : " [可选]")
                        .append(": ").append(param.description()).append("\n");
            }
        }
        return sb.toString();
    }
}
