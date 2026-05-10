package com.warehouse.agent.tool;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Agent 工具调用上下文。
 * question 保存用户原始问题，arguments 保存模型在 TOOL[工具名]{...} 中给出的结构化参数。
 * 工具优先使用 arguments；为了兼容旧工具，normalizedQuestion 会把参数值拼回检索文本中。
 */
public record AgentToolContext(String question,
                               Long userId,
                               String role,
                               Map<String, Object> arguments) {

    public AgentToolContext(String question, Long userId, String role) {
        this(question, userId, role, Map.of());
    }

    public String normalizedQuestion() {
        String base = question == null ? "" : question.trim().replaceAll("\\s+", " ");
        String argText = safeArguments().values().stream()
                .filter(value -> value != null && !String.valueOf(value).isBlank())
                .map(String::valueOf)
                .collect(Collectors.joining(" "));
        return (base + " " + argText).trim().replaceAll("\\s+", " ");
    }

    public Map<String, Object> safeArguments() {
        return arguments == null ? Map.of() : new LinkedHashMap<>(arguments);
    }

    public String stringArg(String name) {
        Object value = safeArguments().get(name);
        return value == null ? "" : String.valueOf(value).trim();
    }

    public Integer intArg(String name) {
        Object value = safeArguments().get(name);
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value == null || String.valueOf(value).isBlank()) {
            return null;
        }
        try {
            return Integer.parseInt(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    public boolean booleanArg(String name) {
        Object value = safeArguments().get(name);
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value == null) {
            return false;
        }
        String text = String.valueOf(value).trim();
        return "true".equalsIgnoreCase(text) || "1".equals(text) || "是".equals(text) || "已确认".equals(text);
    }
}
