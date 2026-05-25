package com.warehouse.controller;

import com.warehouse.common.Result;
import com.warehouse.common.RequestUserContext;
import com.warehouse.service.PermissionService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/permissions")
public class PermissionController {

    private final PermissionService permissionService;

    public PermissionController(PermissionService permissionService) {
        this.permissionService = permissionService;
    }

    @GetMapping("/me")
    public Result<Map<String, Object>> currentPermissions(HttpServletRequest request) {
        return Result.success(permissionService.snapshot(RequestUserContext.currentUserId(request)));
    }
}
