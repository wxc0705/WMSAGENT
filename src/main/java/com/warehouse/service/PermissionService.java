package com.warehouse.service;

import com.warehouse.common.BusinessException;
import com.warehouse.common.RoleNormalizer;
import com.warehouse.entity.PermissionGrant;
import com.warehouse.mapper.PermissionMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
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

    private final PermissionMapper permissionMapper;
    private final Map<String, List<PermissionNeed>> agentToolPermissions = createAgentToolPermissions();

    public PermissionService(PermissionMapper permissionMapper) {
        this.permissionMapper = permissionMapper;
    }

    public String normalizeRole(String role) {
        return RoleNormalizer.normalize(role);
    }

    public boolean isAdministrator(String role) {
        return "Administrator".equals(normalizeRole(role));
    }

    public List<String> rolesForUser(Long userId) {
        LinkedHashSet<String> roles = new LinkedHashSet<>();
        if (userId != null) {
            permissionMapper.findActiveRoleNamesByUserId(userId)
                    .forEach(role -> addRole(roles, role));
        }
        return List.copyOf(roles);
    }

    public String resolveEffectiveRole(String requestedRole, List<String> roles) {
        List<String> normalizedRoles = roles == null ? List.of() : roles.stream()
                .map(this::normalizeRole)
                .filter(role -> role != null && !role.isBlank())
                .distinct()
                .toList();
        String normalizedRequested = normalizeRole(requestedRole);
        if (normalizedRequested != null && normalizedRoles.contains(normalizedRequested)) {
            return normalizedRequested;
        }
        if (!normalizedRoles.isEmpty()) {
            return normalizedRoles.get(0);
        }
        return null;
    }

    public boolean hasPagePermission(Long userId, String page) {
        String normalizedPage = normalizePage(page);
        List<String> roles = rolesForUser(userId);
        if (containsAdministrator(roles)) {
            return true;
        }
        return permissionsForUser(userId, roles).containsKey(normalizedPage);
    }

    public boolean hasActionPermission(Long userId, String page, String action) {
        String normalizedPage = normalizePage(page);
        String normalizedAction = normalizeAction(action);
        List<String> roles = rolesForUser(userId);
        if (containsAdministrator(roles)) {
            return true;
        }
        return permissionsForUser(userId, roles)
                .getOrDefault(normalizedPage, Set.of())
                .contains(normalizedAction);
    }

    public boolean canCallAgentTool(Long userId, String toolName) {
        if (toolName == null || toolName.isBlank()) {
            return false;
        }
        if (containsAdministrator(rolesForUser(userId))) {
            return true;
        }
        List<PermissionNeed> needs = agentToolPermissions.get(toolName);
        if (needs == null || needs.isEmpty()) {
            return false;
        }
        return needs.stream().allMatch(need -> hasActionPermission(userId, need.page(), need.action()));
    }

    @Transactional
    public void replaceUserRoles(Long userId, List<String> roles) {
        if (userId == null) {
            throw new BusinessException("用户ID不能为空");
        }
        List<String> normalizedRoles = RoleNormalizer.normalizeAll(roles);
        if (normalizedRoles.isEmpty()) {
            throw new BusinessException("至少需要分配一个角色");
        }
        permissionMapper.deleteUserRoles(userId);
        for (String role : normalizedRoles) {
            Long roleId = permissionMapper.findRoleIdByName(role);
            if (roleId == null) {
                throw new BusinessException("角色不存在或已停用：" + role);
            }
            permissionMapper.insertUserRole(userId, roleId);
        }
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

    public Map<String, Object> snapshot(Long userId) {
        List<String> roles = rolesForUser(userId);
        String primaryRole = resolveEffectiveRole(null, roles);
        Map<String, Set<String>> permissions = permissionsForUser(userId, roles);

        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("role", primaryRole);
        snapshot.put("roles", roles);
        snapshot.put("permissions", permissions);
        snapshot.put("firstAccessibleRoute", firstAccessibleRoute(permissions));
        return snapshot;
    }

    private boolean containsAdministrator(List<String> roles) {
        return roles != null && roles.stream().anyMatch(this::isAdministrator);
    }

    private Map<String, Set<String>> permissionsForUser(Long userId, List<String> roles) {
        if (userId == null) {
            return Map.of();
        }
        if (containsAdministrator(roles)) {
            return allActivePermissions();
        }
        return toPermissionMap(permissionMapper.findPermissionsByUserId(userId));
    }

    private Map<String, Set<String>> allActivePermissions() {
        return toPermissionMap(permissionMapper.findAllActivePermissions());
    }

    private Map<String, Set<String>> toPermissionMap(List<PermissionGrant> rows) {
        Map<String, Set<String>> permissions = new LinkedHashMap<>();
        if (rows == null) {
            return permissions;
        }
        for (PermissionGrant row : rows) {
            if (row == null || row.getPage() == null || row.getAction() == null) {
                continue;
            }
            permissions.computeIfAbsent(normalizePage(row.getPage()), ignored -> new LinkedHashSet<>())
                    .add(normalizeAction(row.getAction()));
        }
        return permissions;
    }

    private String firstAccessibleRoute(Map<String, Set<String>> permissions) {
        for (String page : ROUTE_ORDER) {
            if (permissions.containsKey(page)) {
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

    private String normalizeAction(String action) {
        return action == null ? "" : action.trim().toLowerCase(Locale.ROOT);
    }

    private void addRole(Set<String> roles, String role) {
        String normalizedRole = normalizeRole(role);
        if (normalizedRole != null && !normalizedRole.isBlank()) {
            roles.add(normalizedRole);
        }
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

    private PermissionNeed need(String page, String action) {
        return new PermissionNeed(page, action);
    }

    public record PermissionNeed(String page, String action) {
    }
}
