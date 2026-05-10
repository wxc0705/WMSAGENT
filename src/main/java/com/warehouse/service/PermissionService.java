package com.warehouse.service;

import com.warehouse.common.RoleNormalizer;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Service
public class PermissionService {

    private static final List<String> ROUTE_ORDER = List.of(
            "dashboard",
            "chatAI",
            "agentTrace",
            "supplier",
            "customer",
            "product",
            "warehouse",
            "location",
            "purchase",
            "sales",
            "inventoryTransfer",
            "inventory",
            "inventoryCheck",
            "stockInApproval",
            "stockOutApproval",
            "system",
            "reports"
    );

    private final Map<String, Map<String, Set<String>>> permissionMap = createPermissionMap();
    private final Map<String, List<PermissionNeed>> agentToolPermissions = createAgentToolPermissions();

    public String normalizeRole(String role) {
        return RoleNormalizer.normalize(role);
    }

    public boolean isAdministrator(String role) {
        return "Administrator".equals(normalizeRole(role));
    }

    public boolean hasPagePermission(String role, String page) {
        String normalizedRole = normalizeRole(role);
        String normalizedPage = normalizePage(page);
        return isAdministrator(normalizedRole)
                || permissionMap.getOrDefault(normalizedRole, Map.of()).containsKey(normalizedPage);
    }

    public boolean hasActionPermission(String role, String page, String action) {
        String normalizedRole = normalizeRole(role);
        String normalizedPage = normalizePage(page);
        if (isAdministrator(normalizedRole)) {
            return true;
        }
        return permissionMap.getOrDefault(normalizedRole, Map.of())
                .getOrDefault(normalizedPage, Set.of())
                .contains(action);
    }

    public boolean canCallAgentTool(String role, String toolName) {
        if (toolName == null || toolName.isBlank()) {
            return false;
        }
        if (isAdministrator(role)) {
            return true;
        }
        List<PermissionNeed> needs = agentToolPermissions.get(toolName);
        if (needs == null || needs.isEmpty()) {
            return false;
        }
        // Agent 工具权限必须映射到页面/动作权限，避免“页面不可见但 Agent 可查”的越权洞。
        return needs.stream().allMatch(need -> hasActionPermission(role, need.page(), need.action()));
    }

    public Optional<PermissionNeed> resolveHttpPermission(String uri, String method) {
        if (uri == null || uri.isBlank()) {
            return Optional.empty();
        }
        String path = uri.toLowerCase(Locale.ROOT);

        if (path.contains("/api/permissions")) {
            return Optional.empty();
        }
        if (path.contains("/api/dashboard")) {
            return Optional.of(new PermissionNeed("dashboard", "view"));
        }
        if (path.contains("/api/reports")) {
            return Optional.of(new PermissionNeed("reports", "view"));
        }
        if (path.contains("/api/agent/traces")) {
            return Optional.of(new PermissionNeed("agentTrace", "view"));
        }
        if (path.contains("/api/agent/documents/upload")) {
            return Optional.of(new PermissionNeed("chatAI", "upload"));
        }
        if (path.contains("/api/agent/scene/inventory/")) {
            return Optional.of(new PermissionNeed("inventory", "view"));
        }
        if (path.contains("/api/agent/scene/reports/")) {
            return Optional.of(new PermissionNeed("reports", "view"));
        }
        if (path.contains("/api/agent/scene/purchase/")) {
            return Optional.of(new PermissionNeed("purchase", "view"));
        }
        if (path.contains("/api/agent/scene/sales/")) {
            return Optional.of(new PermissionNeed("sales", "view"));
        }
        if (path.contains("/api/agent/scene/dashboard/")) {
            return Optional.of(new PermissionNeed("dashboard", "view"));
        }
        if (path.contains("/api/agent")) {
            return Optional.of(new PermissionNeed("chatAI", "view"));
        }
        if (path.contains("/api/user/info")) {
            return Optional.empty();
        }
        if (path.contains("/api/user")) {
            if (path.contains("/logout")) {
                return Optional.empty();
            }
            return Optional.of(new PermissionNeed("system", crudAction(path, method)));
        }
        if (path.contains("/api/system/setting")) {
            return Optional.of(new PermissionNeed("system", crudAction(path, method)));
        }
        if (path.contains("/api/supplier")) {
            return Optional.of(new PermissionNeed("supplier", crudAction(path, method)));
        }
        if (path.contains("/api/customer")) {
            return Optional.of(new PermissionNeed("customer", crudAction(path, method)));
        }
        if (path.contains("/api/product")) {
            return Optional.of(new PermissionNeed("product", crudAction(path, method)));
        }
        if (path.contains("/api/purchase")) {
            return Optional.of(new PermissionNeed("purchase", path.contains("/audit/") ? "approve" : crudAction(path, method)));
        }
        if (path.contains("/api/sales")) {
            return Optional.of(new PermissionNeed("sales", path.contains("/audit/") ? "approve" : crudAction(path, method)));
        }
        if (path.contains("/api/warehouse") || path.contains("/api/location")) {
            return Optional.of(new PermissionNeed(path.contains("/api/warehouse") ? "warehouse" : "location", crudAction(path, method)));
        }
        if (path.contains("/api/inventory/transfer/request-sales")) {
            return Optional.of(new PermissionNeed("stockOutApproval", "add"));
        }
        if (path.contains("/api/inventory/transfer")) {
            return Optional.of(new PermissionNeed("inventoryTransfer", crudAction(path, method)));
        }
        if (path.contains("/api/inventory")) {
            return Optional.of(new PermissionNeed("inventory", crudAction(path, method)));
        }
        if (path.contains("/api/stocktake")) {
            if (path.contains("/create")) {
                return Optional.of(new PermissionNeed("inventoryCheck", "add"));
            }
            if (path.contains("/updateitem") || path.contains("/finish/")) {
                return Optional.of(new PermissionNeed("inventoryCheck", "edit"));
            }
            return Optional.of(new PermissionNeed("inventoryCheck", "view"));
        }
        if (path.contains("/api/stockin/approval")) {
            return Optional.of(new PermissionNeed("stockInApproval", crudAction(path, method)));
        }
        if (path.contains("/api/stockin")) {
            if (path.contains("/create")) {
                return Optional.of(new PermissionNeed("stockInApproval", "add"));
            }
            if (path.contains("/confirm/")) {
                return Optional.of(new PermissionNeed("stockInApproval", "approve"));
            }
            return Optional.of(new PermissionNeed("stockInApproval", "view"));
        }
        if (path.contains("/api/stockout/approval")) {
            return Optional.of(new PermissionNeed("stockOutApproval", crudAction(path, method)));
        }
        if (path.contains("/api/stockout")) {
            if (path.contains("/create")) {
                return Optional.of(new PermissionNeed("stockOutApproval", "add"));
            }
            if (path.contains("/confirm/")) {
                return Optional.of(new PermissionNeed("stockOutApproval", "approve"));
            }
            return Optional.of(new PermissionNeed("stockOutApproval", "view"));
        }
        return Optional.empty();
    }

    public Map<String, Object> snapshot(String role) {
        String normalizedRole = normalizeRole(role);
        Map<String, Set<String>> permissions = isAdministrator(normalizedRole)
                ? permissionMap.getOrDefault("Administrator", Map.of())
                : permissionMap.getOrDefault(normalizedRole, Map.of());

        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("role", normalizedRole);
        snapshot.put("permissions", permissions);
        snapshot.put("firstAccessibleRoute", firstAccessibleRoute(normalizedRole));
        return snapshot;
    }

    private String firstAccessibleRoute(String role) {
        for (String page : ROUTE_ORDER) {
            if (hasPagePermission(role, page)) {
                return "/" + page;
            }
        }
        return "/login";
    }

    private String normalizePage(String page) {
        if (page == null) {
            return "";
        }
        String text = page.trim();
        return switch (text.toLowerCase(Locale.ROOT)) {
            case "agent", "chatai" -> "chatAI";
            case "agenttrace" -> "agentTrace";
            case "inventorytransfer" -> "inventoryTransfer";
            case "inventorycheck" -> "inventoryCheck";
            case "stockinapproval" -> "stockInApproval";
            case "stockoutapproval" -> "stockOutApproval";
            case "user", "usermanagement" -> "system";
            default -> text.toLowerCase(Locale.ROOT);
        };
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

    private Map<String, Map<String, Set<String>>> createPermissionMap() {
        Map<String, Map<String, Set<String>>> map = new HashMap<>();
        map.put("Administrator", rolePermissions(
                entry("dashboard", "view"),
                entry("chatAI", "view", "upload"),
                entry("agentTrace", "view"),
                entry("supplier", "add", "edit", "delete", "view"),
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
                entry("chatAI", "view"),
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
                entry("chatAI", "view"),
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
                entry("chatAI", "view"),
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

    private Map<String, List<PermissionNeed>> createAgentToolPermissions() {
        Map<String, List<PermissionNeed>> map = new HashMap<>();
        map.put("inventory_query", List.of(need("inventory", "view")));
        map.put("customer_query", List.of(need("customer", "view")));
        map.put("supplier_query", List.of(need("supplier", "view")));
        map.put("sales_order_query", List.of(need("sales", "view")));
        map.put("stock_in_query", List.of(need("stockInApproval", "view")));
        map.put("stock_out_query", List.of(need("stockOutApproval", "view")));
        map.put("warehouse_location_query", List.of(need("warehouse", "view"), need("location", "view")));
        map.put("inventory_flow_query", List.of(need("inventory", "view")));
        map.put("sales_trend_query", List.of(need("sales", "view")));
        map.put("purchase_record_query", List.of(need("purchase", "view")));
        map.put("transfer_record_query", List.of(need("inventoryTransfer", "view")));
        map.put("inventory_anomaly_analysis", List.of(need("inventory", "view")));
        map.put("replenishment_advice", List.of(need("inventory", "view"), need("purchase", "view")));
        map.put("transfer_advice", List.of(need("inventoryTransfer", "view")));
        map.put("slow_moving_product_analysis", List.of(need("inventory", "view"), need("reports", "view")));
        map.put("hot_product_analysis", List.of(need("sales", "view"), need("reports", "view")));
        map.put("purchase_analysis", List.of(need("purchase", "view"), need("reports", "view")));
        map.put("create_replenishment_suggestion", List.of(need("purchase", "add")));
        map.put("create_transfer_suggestion", List.of(need("inventoryTransfer", "add")));
        return map;
    }

    @SafeVarargs
    private Map<String, Set<String>> rolePermissions(Map.Entry<String, Set<String>>... entries) {
        Map<String, Set<String>> map = new LinkedHashMap<>();
        for (Map.Entry<String, Set<String>> entry : entries) {
            map.put(entry.getKey(), entry.getValue());
        }
        return map;
    }

    private Map.Entry<String, Set<String>> entry(String page, String... actions) {
        return Map.entry(page, Set.of(actions));
    }

    private PermissionNeed need(String page, String action) {
        return new PermissionNeed(page, action);
    }

    public record PermissionNeed(String page, String action) {
    }
}
