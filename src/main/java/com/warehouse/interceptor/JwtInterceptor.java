package com.warehouse.interceptor;

import com.warehouse.common.JwtUtil;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.util.*;

@Component
public class JwtInterceptor implements HandlerInterceptor {

    private static final Map<String, Map<String, Set<String>>> PERMISSION_MAP = createPermissionMap();

    @Autowired
    private JwtUtil jwtUtil;

    private static Map<String, Map<String, Set<String>>> createPermissionMap() {
        Map<String, Map<String, Set<String>>> map = new HashMap<>();
        map.put("Administrator", rolePermissions(
                entry("supplier", "add", "edit", "delete", "view"),
                entry("dashboard", "view"),
                entry("customer", "add", "edit", "delete", "view"),
                entry("product", "add", "edit", "delete", "view"),
                entry("purchase", "add", "edit", "delete", "view", "approve"),
                entry("sales", "add", "edit", "delete", "view", "approve"),
                entry("warehouse", "add", "edit", "delete", "view"),
                entry("location", "add", "edit", "delete", "view"),
                entry("inventoryTransfer", "add", "edit", "delete", "view"),
                entry("inventory", "add", "edit", "delete", "view"),
                entry("inventoryCheck", "add", "edit", "delete", "view"),
                entry("stockInApproval", "add", "approve", "view"),
                entry("stockOutApproval", "add", "approve", "view"),
                entry("system", "add", "edit", "delete", "view"),
                entry("reports", "view")
        ));
        map.put("Purchasing Staff", rolePermissions(
                entry("dashboard", "view"),
                entry("supplier", "add", "edit", "view"),
                entry("product", "view"),
                entry("warehouse", "view"),
                entry("location", "view"),
                entry("purchase", "add", "edit", "delete", "view"),
                entry("stockInApproval", "add", "view"),
                entry("reports", "view")
        ));
        map.put("Sales Staff", rolePermissions(
                entry("dashboard", "view"),
                entry("customer", "add", "edit", "view"),
                entry("product", "view"),
                entry("warehouse", "view"),
                entry("location", "view"),
                entry("sales", "add", "edit", "delete", "view"),
                entry("stockOutApproval", "add", "view"),
                entry("reports", "view")
        ));
        map.put("Warehouse Staff", rolePermissions(
                entry("dashboard", "view"),
                entry("product", "view"),
                entry("warehouse", "add", "edit", "delete", "view"),
                entry("location", "add", "edit", "delete", "view"),
                entry("inventoryTransfer", "add", "edit", "delete", "view"),
                entry("inventory", "add", "edit", "delete", "view"),
                entry("inventoryCheck", "add", "edit", "delete", "view"),
                entry("stockInApproval", "approve", "view"),
                entry("stockOutApproval", "approve", "view"),
                entry("reports", "view")
        ));
        return map;
    }

    @SafeVarargs
    private static Map<String, Set<String>> rolePermissions(Map.Entry<String, Set<String>>... entries) {
        Map<String, Set<String>> map = new HashMap<>();
        for (Map.Entry<String, Set<String>> entry : entries) {
            map.put(entry.getKey(), entry.getValue());
        }
        return map;
    }

    private static Map.Entry<String, Set<String>> entry(String page, String... actions) {
        return Map.entry(page, new HashSet<>(Set.of(actions)));
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String uri = request.getRequestURI();
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        boolean isLogin = uri.endsWith("/api/user/login") || uri.endsWith("/user/login");
        boolean isRegister = uri.endsWith("/api/user/register") || uri.endsWith("/user/register");
        boolean isLogout = uri.endsWith("/api/user/logout") || uri.endsWith("/user/logout");
        if (isLogin || isRegister || isLogout) {
            return true;
        }

        String token = request.getHeader("Authorization");
        if (token == null || !token.startsWith("Bearer ")) {
            writeJson(response, 401, "未登录");
            return false;
        }

        token = token.substring(7);
        try {
            Claims claims = jwtUtil.parseToken(token);
            String role = normalizeRole((String) claims.get("role"));
            request.setAttribute("userId", Long.parseLong(claims.getSubject()));
            request.setAttribute("username", claims.get("username"));
            request.setAttribute("role", role);

            PermissionNeed need = resolvePermission(uri, request.getMethod());
            if (need != null && !hasPermission(role, need.page(), need.action())) {
                writeJson(response, 403, "无权限访问该业务操作");
                return false;
            }
            return true;
        } catch (Exception e) {
            writeJson(response, 401, "token无效");
            return false;
        }
    }

    private boolean hasPermission(String role, String page, String action) {
        if ("Administrator".equals(role)) {
            return true;
        }
        return PERMISSION_MAP.getOrDefault(role, Map.of())
                .getOrDefault(page, Set.of())
                .contains(action);
    }

    private PermissionNeed resolvePermission(String uri, String method) {
        String path = uri.toLowerCase(Locale.ROOT);

        if (path.contains("/api/dashboard")) {
            return new PermissionNeed("dashboard", "view");
        }
        if (path.contains("/api/reports")) {
            return new PermissionNeed("reports", "view");
        }
        if (path.contains("/api/ai")) {
            return new PermissionNeed("system", "view");
        }
        if (path.contains("/api/user")) {
            if (path.contains("/logout")) {
                return null;
            }
            return new PermissionNeed("system", crudAction(path, method));
        }
        if (path.contains("/api/system/setting")) {
            return new PermissionNeed("system", crudAction(path, method));
        }
        if (path.contains("/api/supplier")) {
            return new PermissionNeed("supplier", crudAction(path, method));
        }
        if (path.contains("/api/customer")) {
            return new PermissionNeed("customer", crudAction(path, method));
        }
        if (path.contains("/api/product")) {
            return new PermissionNeed("product", crudAction(path, method));
        }
        if (path.contains("/api/purchase")) {
            return new PermissionNeed("purchase", path.contains("/audit/") ? "approve" : crudAction(path, method));
        }
        if (path.contains("/api/sales")) {
            return new PermissionNeed("sales", path.contains("/audit/") ? "approve" : crudAction(path, method));
        }
        if (path.contains("/api/warehouse") || path.contains("/api/location")) {
            return new PermissionNeed(path.contains("/api/warehouse") ? "warehouse" : "location", crudAction(path, method));
        }
        if (path.contains("/api/inventory/transfer/request-sales")) {
            return new PermissionNeed("stockOutApproval", "add");
        }
        if (path.contains("/api/inventory/transfer")) {
            return new PermissionNeed("inventoryTransfer", crudAction(path, method));
        }
        if (path.contains("/api/inventory")) {
            return new PermissionNeed("inventory", crudAction(path, method));
        }
        if (path.contains("/api/stocktake")) {
            if (path.contains("/create")) {
                return new PermissionNeed("inventoryCheck", "add");
            }
            if (path.contains("/updateitem") || path.contains("/finish/")) {
                return new PermissionNeed("inventoryCheck", "edit");
            }
            return new PermissionNeed("inventoryCheck", "view");
        }
        if (path.contains("/api/stockin/approval")) {
            return new PermissionNeed("stockInApproval", crudAction(path, method));
        }
        if (path.contains("/api/stockin")) {
            if (path.contains("/create")) {
                return new PermissionNeed("stockInApproval", "add");
            }
            if (path.contains("/confirm/")) {
                return new PermissionNeed("stockInApproval", "approve");
            }
            return new PermissionNeed("stockInApproval", "view");
        }
        if (path.contains("/api/stockout/approval")) {
            return new PermissionNeed("stockOutApproval", crudAction(path, method));
        }
        if (path.contains("/api/stockout")) {
            if (path.contains("/create")) {
                return new PermissionNeed("stockOutApproval", "add");
            }
            if (path.contains("/confirm/")) {
                return new PermissionNeed("stockOutApproval", "approve");
            }
            return new PermissionNeed("stockOutApproval", "view");
        }
        return null;
    }

    private String crudAction(String path, String method) {
        String normalizedMethod = method == null ? "" : method.toUpperCase(Locale.ROOT);
        if (path.contains("/add") || path.contains("/create")) {
            return "add";
        }
        if (path.contains("/update") || path.contains("/finish/") || path.contains("/status")
                || "PUT".equals(normalizedMethod) || "PATCH".equals(normalizedMethod)) {
            return "edit";
        }
        if (path.contains("/delete") || "DELETE".equals(normalizedMethod)) {
            return "delete";
        }
        return "view";
    }

    private String normalizeRole(String rawRole) {
        if (rawRole == null) {
            return null;
        }
        String role = rawRole.trim();
        switch (role.toUpperCase(Locale.ROOT)) {
            case "ADMIN":
            case "ADMINISTRATOR":
            case "系统管理员":
            case "管理员":
                return "Administrator";
            case "WORKER":
            case "WAREHOUSE":
            case "WAREHOUSE_STAFF":
            case "WAREHOUSE STAFF":
            case "仓库专员":
                return "Warehouse Staff";
            case "PURCHASING":
            case "PURCHASING_STAFF":
            case "PURCHASING STAFF":
            case "采购专员":
                return "Purchasing Staff";
            case "SALES":
            case "SALES_STAFF":
            case "SALES STAFF":
            case "销售专员":
                return "Sales Staff";
            default:
                return role;
        }
    }

    private void writeJson(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":" + status + ",\"message\":\"" + message + "\",\"data\":null}");
    }

    private record PermissionNeed(String page, String action) {
    }
}
