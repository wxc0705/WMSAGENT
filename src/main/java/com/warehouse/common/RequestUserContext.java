package com.warehouse.common;

import jakarta.servlet.http.HttpServletRequest;

import java.util.List;

public final class RequestUserContext {

    private RequestUserContext() {
    }

    public static Long currentUserId(HttpServletRequest request) {
        Object value = request.getAttribute("userId");
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value != null && !String.valueOf(value).isBlank()) {
            return Long.valueOf(String.valueOf(value));
        }
        throw new BusinessException("无法获取当前登录用户");
    }

    public static String currentUserRole(HttpServletRequest request) {
        Object value = request.getAttribute("role");
        return value == null ? null : String.valueOf(value);
    }

    @SuppressWarnings("unchecked")
    public static List<String> currentUserRoles(HttpServletRequest request) {
        Object value = request.getAttribute("roles");
        if (value instanceof List<?> list) {
            return (List<String>) list;
        }
        String role = currentUserRole(request);
        return role == null || role.isBlank() ? List.of() : List.of(role);
    }
}
