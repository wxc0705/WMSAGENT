package com.warehouse.agent.controller;

import com.warehouse.common.BusinessException;
import com.warehouse.common.RequestUserContext;
import com.warehouse.common.Result;
import com.warehouse.agent.entity.AgentTrace;
import com.warehouse.agent.service.AgentTraceService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/agent/traces")
public class AgentTraceController {

    private final AgentTraceService traceService;

    public AgentTraceController(AgentTraceService traceService) {
        this.traceService = traceService;
    }

    @GetMapping
    public Result<List<AgentTrace>> list(@RequestParam(required = false) String route,
                                         @RequestParam(required = false) Boolean success,
                                         @RequestParam(required = false) String keyword,
                                         @RequestParam(required = false, defaultValue = "50") Integer limit,
                                         HttpServletRequest request) {
        return Result.success(traceService.list(
                RequestUserContext.currentUserId(request),
                RequestUserContext.currentUserRole(request),
                route,
                success,
                keyword,
                limit
        ));
    }

    @GetMapping("/{id}")
    public Result<Map<String, Object>> detail(@PathVariable Long id,
                                              HttpServletRequest request) {
        Map<String, Object> detail = traceService.detail(
                id,
                RequestUserContext.currentUserId(request),
                RequestUserContext.currentUserRole(request)
        );
        if (detail.isEmpty()) {
            throw BusinessException.forbidden("Trace 不存在或无权查看");
        }
        return Result.success(detail);
    }

}
