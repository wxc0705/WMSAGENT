package com.warehouse.common;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

public final class RoleNormalizer {

    private RoleNormalizer() {
    }

    public static String normalize(String rawRole) {
        if (rawRole == null) {
            return null;
        }
        String role = rawRole.trim();
        return switch (role.toUpperCase(Locale.ROOT)) {
            case "ADMIN", "ADMINISTRATOR", "MANAGER", "SYSTEM_ADMIN", "SYSTEM ADMIN", "管理员", "系统管理员" -> "Administrator";
            case "WORKER", "WAREHOUSE", "WAREHOUSE_STAFF", "WAREHOUSE STAFF", "仓库专员", "仓储专员" -> "Warehouse Staff";
            case "PURCHASING", "PURCHASING_STAFF", "PURCHASING STAFF", "采购专员" -> "Purchasing Staff";
            case "SALES", "SALES_STAFF", "SALES STAFF", "销售专员" -> "Sales Staff";
            default -> role;
        };
    }

    public static List<String> normalizeAll(Collection<String> roles) {
        if (roles == null) {
            return List.of();
        }
        return roles.stream()
                .map(RoleNormalizer::normalize)
                .filter(role -> role != null && !role.isBlank())
                .distinct()
                .toList();
    }
}
