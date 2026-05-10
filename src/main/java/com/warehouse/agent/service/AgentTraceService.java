package com.warehouse.agent.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.warehouse.agent.AgentConstants;
import com.warehouse.agent.entity.AgentTrace;
import com.warehouse.agent.entity.AgentTraceStep;
import com.warehouse.agent.mapper.AgentTraceMapper;
import com.warehouse.agent.mapper.AgentTraceStepMapper;
import com.warehouse.service.PermissionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AgentTraceService {

    private static final Logger log = LoggerFactory.getLogger(AgentTraceService.class);

    private final AgentTraceMapper traceMapper;
    private final AgentTraceStepMapper stepMapper;
    private final ObjectMapper objectMapper;
    private final PermissionService permissionService;
    private final String modelName;

    public AgentTraceService(AgentTraceMapper traceMapper,
                             AgentTraceStepMapper stepMapper,
                             ObjectMapper objectMapper,
                             PermissionService permissionService,
                             @Value("${ollama.model}") String modelName) {
        this.traceMapper = traceMapper;
        this.stepMapper = stepMapper;
        this.objectMapper = objectMapper;
        this.permissionService = permissionService;
        this.modelName = modelName;
    }

    // Trace 开始方法，记录会话，用户角色，问题
    public Long start(Long conversationId, Long userId, String role, String question) {
        try {
            AgentTrace trace = new AgentTrace();
            trace.setConversationId(conversationId);
            trace.setUserId(userId);
            trace.setRole(role);
            trace.setOriginalQuestion(question);
            trace.setCorrectedQuestion(question);
            trace.setSuccess(false);
            trace.setModelName(modelName);
            traceMapper.insert(trace);
            return trace.getId();
        } catch (Exception e) {
            log.warn("[AgentTrace] start failed", e);
            return null;
        }
    }

    public void markCorrection(Long traceId, String correctedQuestion) {
        if (traceId == null) return;
        try {
            traceMapper.updateCorrection(traceId, correctedQuestion);
        } catch (Exception e) {
            log.warn("[AgentTrace] markCorrection failed, traceId={}", traceId, e);
        }
    }

    public void markRoute(Long traceId, String route) {
        if (traceId == null) return;
        try {
            String normalizedRoute = AgentConstants.normalizeRoute(route);
            if (normalizedRoute.isEmpty()) {
                log.warn("[AgentTrace] skip invalid route, traceId={}, route={}", traceId, route);
                return;
            }
            traceMapper.updateRoute(traceId, normalizedRoute);
        } catch (Exception e) {
            log.warn("[AgentTrace] markRoute failed, traceId={}", traceId, e);
        }
    }

    public void complete(Long traceId, String intent, String answer, boolean success, String errorMessage, long startedAt) {
        if (traceId == null) return;
        try {
            traceMapper.complete(
                    traceId,
                    intent,
                    limit(answer, 12000),
                    success,
                    limit(errorMessage, 2000),
                    Math.max(0, System.currentTimeMillis() - startedAt)
            );
        } catch (Exception e) {
            log.warn("[AgentTrace] complete failed, traceId={}", traceId, e);
        }
    }

    // Trace 中的步骤方法
    public void step(Long traceId,
                     int stepNo,
                     String stepType,
                     String thought,
                     String actionType,
                     String actionName,
                     Object actionArguments,
                     String observation,
                     String sqlText,
                     Object data,
                     Integer rowCount,
                     boolean success,
                     String errorMessage,
                     long durationMs) {
        if (traceId == null) return;
        try {
            AgentTraceStep step = new AgentTraceStep();
            step.setTraceId(traceId);
            step.setStepNo(stepNo);
            step.setStepType(stepType);
            step.setThought(limit(thought, 4000));
            step.setActionType(actionType);
            step.setActionName(actionName);
            step.setActionArguments(toJson(actionArguments));
            step.setObservation(limit(observation, 8000));
            step.setSqlText(limit(sqlText, 12000));
            step.setDataJson(toJson(data));
            step.setRowCount(rowCount);
            step.setSuccess(success);
            step.setErrorMessage(limit(errorMessage, 2000));
            step.setDurationMs(Math.max(0, durationMs));
            stepMapper.insert(step);
        } catch (Exception e) {
            log.warn("[AgentTrace] step failed, traceId={}, stepType={}", traceId, stepType, e);
        }
    }

    public List<AgentTrace> list(Long userId,
                                 String role,
                                 String route,
                                 Boolean success,
                                 String keyword,
                                 Integer limit) {
        boolean admin = isAdminRole(role);
        int safeLimit = limit == null ? 50 : Math.max(1, Math.min(limit, 200));
        String normalizedRoute = normalizeRouteFilter(route);
        if (normalizedRoute == null && route != null && !route.isBlank()) {
            return List.of();
        }
        return traceMapper.selectList(userId, admin, normalizedRoute, success, blankToNull(keyword), safeLimit);
    }

    public Map<String, Object> detail(Long id, Long userId, String role) {
        AgentTrace trace = traceMapper.findById(id);
        if (trace == null) {
            return Map.of();
        }
        if (!isAdminRole(role) && (userId == null || !userId.equals(trace.getUserId()))) {
            return Map.of();
        }
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("trace", trace);
        detail.put("steps", stepMapper.selectByTraceId(id));
        return detail;
    }

    private boolean isAdminRole(String role) {
        return permissionService.isAdministrator(role);
    }

    private String toJson(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof String text) {
            return limit(text, 12000);
        }
        try {
            return limit(objectMapper.writeValueAsString(value), 12000);
        } catch (Exception e) {
            return limit(String.valueOf(value), 12000);
        }
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String normalizeRouteFilter(String route) {
        if (route == null || route.isBlank()) {
            return null;
        }
        String normalizedRoute = AgentConstants.normalizeRoute(route);
        return normalizedRoute.isEmpty() ? null : normalizedRoute;
    }

    private String limit(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() > maxLength ? value.substring(0, maxLength) : value;
    }
}
