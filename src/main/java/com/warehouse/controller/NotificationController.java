package com.warehouse.controller;

import com.warehouse.common.RequestUserContext;
import com.warehouse.common.Result;
import com.warehouse.common.RoleNormalizer;
import com.warehouse.entity.BizNotification;
import com.warehouse.mapper.BizNotificationMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.Data;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final BizNotificationMapper bizNotificationMapper;

    public NotificationController(BizNotificationMapper bizNotificationMapper) {
        this.bizNotificationMapper = bizNotificationMapper;
    }

    @GetMapping("/unread")
    public Result<List<BizNotification>> unread(@RequestParam(required = false) Integer limit,
                                                HttpServletRequest request) {
        UserScope scope = currentScope(request);
        return Result.success(bizNotificationMapper.selectUnread(
                scope.userId(),
                scope.role(),
                normalizeLimit(limit, 20, 100)
        ));
    }

    @GetMapping("/recent")
    public Result<List<BizNotification>> recent(@RequestParam(required = false) Integer limit,
                                                HttpServletRequest request) {
        UserScope scope = currentScope(request);
        return Result.success(bizNotificationMapper.selectRecent(
                scope.userId(),
                scope.role(),
                normalizeLimit(limit, 30, 100)
        ));
    }

    @GetMapping("/unread-count")
    public Result<Integer> unreadCount(HttpServletRequest request) {
        UserScope scope = currentScope(request);
        return Result.success(bizNotificationMapper.countUnread(scope.userId(), scope.role()));
    }

    @PostMapping("/read/{id}")
    public Result<Integer> markRead(@PathVariable Long id, HttpServletRequest request) {
        UserScope scope = currentScope(request);
        return Result.success(bizNotificationMapper.markRead(id, scope.userId(), scope.role()));
    }

    @PostMapping("/read")
    public Result<Integer> markReadBatch(@Valid @RequestBody NotificationReadRequest readRequest,
                                         HttpServletRequest request) {
        if (readRequest == null || readRequest.getIds() == null || readRequest.getIds().isEmpty()) {
            return Result.success(0);
        }
        UserScope scope = currentScope(request);
        return Result.success(bizNotificationMapper.markReadBatch(readRequest.getIds(), scope.userId(), scope.role()));
    }

    @PostMapping("/read-all")
    public Result<Integer> markAllRead(HttpServletRequest request) {
        UserScope scope = currentScope(request);
        return Result.success(bizNotificationMapper.markAllRead(scope.userId(), scope.role()));
    }

    private UserScope currentScope(HttpServletRequest request) {
        Long userId = RequestUserContext.currentUserId(request);
        String role = RoleNormalizer.normalize(RequestUserContext.currentUserRole(request));
        return new UserScope(userId, role);
    }

    private int normalizeLimit(Integer limit, int defaultValue, int maxValue) {
        if (limit == null) {
            return defaultValue;
        }
        return Math.max(1, Math.min(limit, maxValue));
    }

    @Data
    static class NotificationReadRequest {
        private List<Long> ids;
    }

    private record UserScope(Long userId, String role) {
    }
}
