package com.warehouse.controller;

import com.warehouse.common.Result;
import com.warehouse.common.RoleNormalizer;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE;

    private final JdbcTemplate jdbcTemplate;

    public DashboardController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/data")
    public Result<Map<String, Object>> getDashboardData(HttpServletRequest request) {
        String role = RoleNormalizer.normalize((String) request.getAttribute("role"));
        Long userId = (Long) request.getAttribute("userId");

        Map<String, Object> summary = buildSummary(role, userId);
        Map<String, Object> data = new HashMap<>();
        data.put("role", role);
        data.put("profile", buildProfile(role));
        data.put("summary", summary);
        data.put("metricGroups", buildMetricGroups(role, summary));
        data.put("amountCards", buildAmountCards(role, summary));
        data.put("todo", buildTodo(role));
        data.put("flowTrend", buildFlowTrend(role));
        data.put("warehouseStock", buildWarehouseStock());
        data.put("productStock", buildProductStock(role));
        data.put("recentFlows", buildRecentFlows(role));
        return Result.success(data);
    }

    private Map<String, Object> buildProfile(String role) {
        return switch (role == null ? "" : role) {
            case "Purchasing Staff" -> profile("采购专员仪表盘", "采购单、入库申请和低库存补货提醒");
            case "Sales Staff" -> profile("销售专员仪表盘", "销售单、出库申请和销售履约进度");
            case "Warehouse Staff" -> profile("仓库专员仪表盘", "入库确认、出库确认、库存调拨和库存流水");
            default -> profile("业务仪表盘", "采购、销售、仓储和库存业务总览");
        };
    }

    private Map<String, Object> buildSummary(String role, Long userId) {
        Map<String, Object> summary = new HashMap<>();
        summary.put("productCount", queryInt("SELECT COUNT(*) FROM product"));
        summary.put("warehouseCount", queryInt("SELECT COUNT(*) FROM warehouse WHERE COALESCE(status, 1) = 1"));
        summary.put("locationCount", queryInt("SELECT COUNT(*) FROM location WHERE COALESCE(status, 1) = 1"));
        summary.put("totalStock", queryInt("SELECT COALESCE(SUM(COALESCE(stock_num, 0)), 0) FROM inventory"));
        summary.put("lockedStock", queryInt("SELECT COALESCE(SUM(COALESCE(locked_num, 0)), 0) FROM inventory"));
        summary.put("todayInbound", queryInt("""
                SELECT COALESCE(SUM(change_num), 0)
                FROM inventory_flow
                WHERE change_num > 0 AND DATE(create_time) = CURDATE()
                """));
        summary.put("todayOutbound", queryInt("""
                SELECT COALESCE(SUM(ABS(change_num)), 0)
                FROM inventory_flow
                WHERE change_num < 0 AND DATE(create_time) = CURDATE()
                """));
        summary.put("pendingPurchaseAudit", queryInt("""
                SELECT COUNT(*) FROM purchase_order
                WHERE COALESCE(is_deleted, 0) = 0 AND status = 'PENDING'
                """));
        summary.put("pendingSalesAudit", queryInt("""
                SELECT COUNT(*) FROM sales_order
                WHERE COALESCE(is_deleted, 0) = 0 AND status = 'PENDING'
                """));
        summary.put("pendingStockIn", queryInt("""
                SELECT COUNT(*) FROM stock_in
                WHERE status IN ('NEW', 'APPROVED', 'PROCESSING')
                """));
        summary.put("pendingStockOut", queryInt("""
                SELECT COUNT(*) FROM stock_out
                WHERE status IN ('NEW', 'APPROVED', 'PROCESSING')
                """));
        summary.put("pendingTransfer", queryInt("""
                SELECT COUNT(*) FROM inventory_transfer
                WHERE status IN ('PENDING', 'APPROVED', 'PROCESSING')
                """));
        summary.put("purchaseOrderCount", queryInt("""
                SELECT COUNT(*) FROM purchase_order
                WHERE COALESCE(is_deleted, 0) = 0
                """));
        summary.put("purchaseRejected", queryInt("""
                SELECT COUNT(*) FROM purchase_order
                WHERE COALESCE(is_deleted, 0) = 0 AND status = 'REJECTED'
                """));
        summary.put("purchaseReadyForInbound", queryInt("""
                SELECT COUNT(*) FROM purchase_order
                WHERE COALESCE(is_deleted, 0) = 0
                  AND status = 'APPROVED'
                  AND COALESCE(in_status, 'NOT_IN') <> 'ALL_IN'
                  AND COALESCE(apply_in_status, 'NOT_APPLY') IN ('NOT_APPLY', 'NOT_APPLIED')
                """));
        summary.put("purchaseFinishedThisMonth", queryInt("""
                SELECT COUNT(*) FROM purchase_order
                WHERE COALESCE(is_deleted, 0) = 0
                  AND status = 'FINISHED'
                  AND DATE_FORMAT(update_time, '%Y-%m') = DATE_FORMAT(CURDATE(), '%Y-%m')
                """));
        summary.put("salesOrderCount", queryInt("""
                SELECT COUNT(*) FROM sales_order
                WHERE COALESCE(is_deleted, 0) = 0
                """));
        summary.put("salesRejected", queryInt("""
                SELECT COUNT(*) FROM sales_order
                WHERE COALESCE(is_deleted, 0) = 0 AND status = 'REJECTED'
                """));
        summary.put("salesReadyForOutbound", queryInt("""
                SELECT COUNT(*) FROM sales_order
                WHERE COALESCE(is_deleted, 0) = 0
                  AND status = 'APPROVED'
                  AND COALESCE(out_status, 'NOT_OUT') <> 'ALL_OUT'
                  AND COALESCE(apply_out_status, 'NOT_APPLY') IN ('NOT_APPLY', 'NOT_APPLIED')
                """));
        summary.put("salesFinishedThisMonth", queryInt("""
                SELECT COUNT(*) FROM sales_order
                WHERE COALESCE(is_deleted, 0) = 0
                  AND status = 'FINISHED'
                  AND DATE_FORMAT(update_time, '%Y-%m') = DATE_FORMAT(CURDATE(), '%Y-%m')
                """));
        summary.put("lowStockProductCount", queryInt("""
                SELECT COUNT(*)
                FROM product p
                LEFT JOIN (
                    SELECT product_id, SUM(COALESCE(stock_num, 0)) AS stock
                    FROM inventory
                    GROUP BY product_id
                ) inv ON inv.product_id = p.id
                WHERE COALESCE(p.status, 1) = 1
                  AND COALESCE(p.safe_stock, 0) > 0
                  AND COALESCE(inv.stock, 0) <= COALESCE(p.safe_stock, 0)
                """));
        summary.put("monthPurchaseAmount", queryBigDecimal("""
                SELECT COALESCE(SUM(COALESCE(total_amount, 0)), 0)
                FROM purchase_order
                WHERE COALESCE(is_deleted, 0) = 0
                  AND status IN ('APPROVED', 'FINISHED')
                  AND DATE_FORMAT(create_time, '%Y-%m') = DATE_FORMAT(CURDATE(), '%Y-%m')
                """));
        summary.put("monthSalesAmount", queryBigDecimal("""
                SELECT COALESCE(SUM(COALESCE(total_amount, 0)), 0)
                FROM sales_order
                WHERE COALESCE(is_deleted, 0) = 0
                  AND status IN ('APPROVED', 'FINISHED')
                  AND DATE_FORMAT(create_time, '%Y-%m') = DATE_FORMAT(CURDATE(), '%Y-%m')
                """));
        summary.put("unreadNotificationCount", queryUnreadCount(role, userId));
        return summary;
    }

    private List<List<Map<String, Object>>> buildMetricGroups(String role, Map<String, Object> summary) {
        List<List<Map<String, Object>>> groups = new ArrayList<>();
        switch (role == null ? "" : role) {
            case "Purchasing Staff" -> {
                groups.add(List.of(
                        card("采购单总数", summary.get("purchaseOrderCount"), "全部采购业务", "/purchase", null),
                        card("待管理员审核", summary.get("pendingPurchaseAudit"), "已提交采购单", "/purchase", "warning"),
                        card("待申请入库", summary.get("purchaseReadyForInbound"), "审核通过后需发起入库", "/stockInApproval", "positive"),
                        card("低库存商品", summary.get("lowStockProductCount"), "需要补货关注", "/product", "warning")
                ));
                groups.add(List.of(
                        card("本月完成采购", summary.get("purchaseFinishedThisMonth"), "已完成入库闭环", "/purchase", "positive"),
                        card("采购被驳回", summary.get("purchaseRejected"), "需修改后重提", "/purchase", "negative"),
                        card("待确认入库", summary.get("pendingStockIn"), "仓库专员待确认", "/stockInApproval", "warning"),
                        card("未读通知", summary.get("unreadNotificationCount"), "采购相关消息", null, "warning")
                ));
            }
            case "Sales Staff" -> {
                groups.add(List.of(
                        card("销售单总数", summary.get("salesOrderCount"), "全部销售业务", "/sales", null),
                        card("待管理员审核", summary.get("pendingSalesAudit"), "已提交销售单", "/sales", "warning"),
                        card("待申请出库", summary.get("salesReadyForOutbound"), "审核通过后需发起出库", "/stockOutApproval", "positive"),
                        card("待确认出库", summary.get("pendingStockOut"), "仓库专员待确认", "/stockOutApproval", "warning")
                ));
                groups.add(List.of(
                        card("本月完成销售", summary.get("salesFinishedThisMonth"), "已完成出库闭环", "/sales", "positive"),
                        card("销售被驳回", summary.get("salesRejected"), "需修改后重提", "/sales", "negative"),
                        card("今日出库", summary.get("todayOutbound"), "销售出库履约参考", "/stockOutApproval", "negative"),
                        card("未读通知", summary.get("unreadNotificationCount"), "销售相关消息", null, "warning")
                ));
            }
            case "Warehouse Staff" -> {
                groups.add(List.of(
                        card("库存总量", summary.get("totalStock"), "锁定库存 " + summary.get("lockedStock"), "/inventory", null),
                        card("待确认入库", summary.get("pendingStockIn"), "采购入库和其他入库", "/stockInApproval", "warning"),
                        card("待确认出库", summary.get("pendingStockOut"), "销售出库和其他出库", "/stockOutApproval", "warning"),
                        card("待执行调拨", summary.get("pendingTransfer"), "库存调拨任务", "/inventoryTransfer", "warning")
                ));
                groups.add(List.of(
                        card("今日入库", summary.get("todayInbound"), "已确认入库流水", "/stockInApproval", "positive"),
                        card("今日出库", summary.get("todayOutbound"), "已确认出库流水", "/stockOutApproval", "negative"),
                        card("商品 / 仓库 / 库位",
                                summary.get("productCount") + " / " + summary.get("warehouseCount") + " / " + summary.get("locationCount"),
                                "基础资料规模", "/warehouse", null),
                        card("未读通知", summary.get("unreadNotificationCount"), "仓储处理提醒", null, "warning")
                ));
            }
            default -> {
                groups.add(List.of(
                        card("库存总量", summary.get("totalStock"), "锁定库存 " + summary.get("lockedStock"), "/inventory", null),
                        card("今日入库", summary.get("todayInbound"), "已确认入库流水", "/stockInApproval", "positive"),
                        card("今日出库", summary.get("todayOutbound"), "已确认出库流水", "/stockOutApproval", "negative"),
                        card("商品 / 仓库 / 库位",
                                summary.get("productCount") + " / " + summary.get("warehouseCount") + " / " + summary.get("locationCount"),
                                "基础资料规模", "/warehouse", null)
                ));
                groups.add(List.of(
                        card("待审核采购", summary.get("pendingPurchaseAudit"), "管理员待审核", "/purchase", "warning"),
                        card("待审核销售", summary.get("pendingSalesAudit"), "管理员待审核", "/sales", "warning"),
                        card("待确认入库", summary.get("pendingStockIn"), "仓库专员待确认", "/stockInApproval", "warning"),
                        card("待确认出库", summary.get("pendingStockOut"), "仓库专员待确认", "/stockOutApproval", "warning")
                ));
            }
        }
        return groups;
    }

    private List<Map<String, Object>> buildAmountCards(String role, Map<String, Object> summary) {
        if ("Purchasing Staff".equals(role)) {
            return List.of(amountCard("本月采购金额", summary.get("monthPurchaseAmount"), "/purchase", "已审核和已完成采购"));
        }
        if ("Sales Staff".equals(role)) {
            return List.of(amountCard("本月销售金额", summary.get("monthSalesAmount"), "/sales", "已审核和已完成销售"));
        }
        if ("Warehouse Staff".equals(role)) {
            return List.of(
                    card("今日入库数量", summary.get("todayInbound"), "已确认入库流水", "/stockInApproval", "positive"),
                    card("今日出库数量", summary.get("todayOutbound"), "已确认出库流水", "/stockOutApproval", "negative")
            );
        }
        return List.of(
                amountCard("本月采购金额", summary.get("monthPurchaseAmount"), "/purchase", "已审核和已完成采购"),
                amountCard("本月销售金额", summary.get("monthSalesAmount"), "/sales", "已审核和已完成销售")
        );
    }

    private List<Map<String, Object>> buildTodo(String role) {
        String sql = switch (role == null ? "" : role) {
            case "Purchasing Staff" -> """
                    SELECT '采购待审核' AS type, order_no AS bizNo, status, create_time AS createTime, '/purchase' AS route
                    FROM purchase_order
                    WHERE COALESCE(is_deleted, 0) = 0 AND status = 'PENDING'
                    UNION ALL
                    SELECT '待申请入库' AS type, order_no AS bizNo, status, create_time AS createTime, '/stockInApproval' AS route
                    FROM purchase_order
                    WHERE COALESCE(is_deleted, 0) = 0
                      AND status = 'APPROVED'
                      AND COALESCE(in_status, 'NOT_IN') <> 'ALL_IN'
                      AND COALESCE(apply_in_status, 'NOT_APPLY') IN ('NOT_APPLY', 'NOT_APPLIED')
                    UNION ALL
                    SELECT '入库处理中' AS type, in_no AS bizNo, status, create_time AS createTime, '/stockInApproval' AS route
                    FROM stock_in
                    WHERE source_type = 'PURCHASE' AND status IN ('NEW', 'APPROVED', 'PROCESSING')
                    UNION ALL
                    SELECT '采购被驳回' AS type, order_no AS bizNo, status, update_time AS createTime, '/purchase' AS route
                    FROM purchase_order
                    WHERE COALESCE(is_deleted, 0) = 0 AND status = 'REJECTED'
                    ORDER BY createTime DESC
                    LIMIT 8
                    """;
            case "Sales Staff" -> """
                    SELECT '销售待审核' AS type, order_no AS bizNo, status, create_time AS createTime, '/sales' AS route
                    FROM sales_order
                    WHERE COALESCE(is_deleted, 0) = 0 AND status = 'PENDING'
                    UNION ALL
                    SELECT '待申请出库' AS type, order_no AS bizNo, status, create_time AS createTime, '/stockOutApproval' AS route
                    FROM sales_order
                    WHERE COALESCE(is_deleted, 0) = 0
                      AND status = 'APPROVED'
                      AND COALESCE(out_status, 'NOT_OUT') <> 'ALL_OUT'
                      AND COALESCE(apply_out_status, 'NOT_APPLY') IN ('NOT_APPLY', 'NOT_APPLIED')
                    UNION ALL
                    SELECT '出库处理中' AS type, out_no AS bizNo, status, create_time AS createTime, '/stockOutApproval' AS route
                    FROM stock_out
                    WHERE source_type = 'SALES' AND status IN ('NEW', 'APPROVED', 'PROCESSING')
                    UNION ALL
                    SELECT '销售被驳回' AS type, order_no AS bizNo, status, update_time AS createTime, '/sales' AS route
                    FROM sales_order
                    WHERE COALESCE(is_deleted, 0) = 0 AND status = 'REJECTED'
                    ORDER BY createTime DESC
                    LIMIT 8
                    """;
            case "Warehouse Staff" -> """
                    SELECT '待确认入库' AS type, in_no AS bizNo, status, create_time AS createTime, '/stockInApproval' AS route
                    FROM stock_in
                    WHERE status IN ('NEW', 'APPROVED', 'PROCESSING')
                    UNION ALL
                    SELECT '待确认出库' AS type, out_no AS bizNo, status, create_time AS createTime, '/stockOutApproval' AS route
                    FROM stock_out
                    WHERE status IN ('NEW', 'APPROVED', 'PROCESSING')
                    UNION ALL
                    SELECT '待执行调拨' AS type, transfer_no AS bizNo, status, create_time AS createTime, '/inventoryTransfer' AS route
                    FROM inventory_transfer
                    WHERE status IN ('PENDING', 'APPROVED', 'PROCESSING')
                    ORDER BY createTime DESC
                    LIMIT 8
                    """;
            default -> """
                    SELECT '采购审核' AS type, order_no AS bizNo, status, create_time AS createTime, '/purchase' AS route
                    FROM purchase_order
                    WHERE COALESCE(is_deleted, 0) = 0 AND status = 'PENDING'
                    UNION ALL
                    SELECT '销售审核' AS type, order_no AS bizNo, status, create_time AS createTime, '/sales' AS route
                    FROM sales_order
                    WHERE COALESCE(is_deleted, 0) = 0 AND status = 'PENDING'
                    UNION ALL
                    SELECT '入库确认' AS type, in_no AS bizNo, status, create_time AS createTime, '/stockInApproval' AS route
                    FROM stock_in
                    WHERE status IN ('NEW', 'APPROVED', 'PROCESSING')
                    UNION ALL
                    SELECT '出库确认' AS type, out_no AS bizNo, status, create_time AS createTime, '/stockOutApproval' AS route
                    FROM stock_out
                    WHERE status IN ('NEW', 'APPROVED', 'PROCESSING')
                    ORDER BY createTime DESC
                    LIMIT 8
                    """;
        };
        return jdbcTemplate.queryForList(sql);
    }

    private List<Map<String, Object>> buildFlowTrend(String role) {
        LocalDate start = LocalDate.now().minusDays(6);
        StringBuilder sql = new StringBuilder("""
                SELECT DATE(create_time) AS date,
                       COALESCE(SUM(CASE WHEN change_num > 0 THEN change_num ELSE 0 END), 0) AS inbound,
                       COALESCE(SUM(CASE WHEN change_num < 0 THEN ABS(change_num) ELSE 0 END), 0) AS outbound
                FROM inventory_flow
                WHERE create_time >= DATE_SUB(CURDATE(), INTERVAL 6 DAY)
                  AND create_time < DATE_ADD(CURDATE(), INTERVAL 1 DAY)
                """);
        appendFlowRoleFilter(sql, role, "");
        sql.append("""
                GROUP BY DATE(create_time)
                """);
        Map<String, Map<String, Object>> byDate = new HashMap<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql.toString())) {
            byDate.put(String.valueOf(row.get("date")), row);
        }
        return start.datesUntil(LocalDate.now().plusDays(1))
                .map(date -> {
                    String key = date.format(DATE_FORMATTER);
                    Map<String, Object> row = byDate.getOrDefault(key, new HashMap<>());
                    Map<String, Object> result = new HashMap<>();
                    result.put("date", key);
                    result.put("inbound", row.getOrDefault("inbound", 0));
                    result.put("outbound", row.getOrDefault("outbound", 0));
                    return result;
                })
                .toList();
    }

    private List<Map<String, Object>> buildWarehouseStock() {
        String sql = """
                SELECT COALESCE(w.warehouse_name, CONCAT('warehouse-', w.id)) AS warehouseName,
                       COALESCE(SUM(COALESCE(i.stock_num, 0)), 0) AS stock
                FROM warehouse w
                LEFT JOIN inventory i ON i.warehouse_id = w.id
                GROUP BY w.id, w.warehouse_name
                ORDER BY stock DESC, w.id ASC
                LIMIT 8
                """;
        return jdbcTemplate.queryForList(sql);
    }

    private List<Map<String, Object>> buildProductStock(String role) {
        String orderBy = "Purchasing Staff".equals(role)
                ? "ORDER BY low_stock_first ASC, stock ASC, p.id ASC"
                : "ORDER BY stock DESC, p.id ASC";
        String sql = """
                SELECT COALESCE(p.sku_code, CONCAT('SKU-', p.id)) AS skuCode,
                       COALESCE(p.product_name, CONCAT('product-', p.id)) AS productName,
                       COALESCE(SUM(COALESCE(i.stock_num, 0)), 0) AS stock,
                       CASE
                           WHEN COALESCE(p.safe_stock, 0) > 0
                            AND COALESCE(SUM(COALESCE(i.stock_num, 0)), 0) <= COALESCE(p.safe_stock, 0)
                           THEN 0 ELSE 1
                       END AS low_stock_first
                FROM product p
                LEFT JOIN inventory i ON i.product_id = p.id
                GROUP BY p.id, p.sku_code, p.product_name, p.safe_stock
                """ + orderBy + "\n" + """
                LIMIT 8
                """;
        return jdbcTemplate.queryForList(sql);
    }

    private List<Map<String, Object>> buildRecentFlows(String role) {
        StringBuilder sql = new StringBuilder("""
                SELECT f.biz_type AS bizType,
                       f.change_num AS changeNum,
                       f.before_stock AS beforeStock,
                       f.after_stock AS afterStock,
                       f.create_time AS createTime,
                       COALESCE(p.product_name, CONCAT('product-', f.product_id)) AS productName,
                       COALESCE(w.warehouse_name, CONCAT('warehouse-', f.warehouse_id)) AS warehouseName
                FROM inventory_flow f
                LEFT JOIN product p ON p.id = f.product_id
                LEFT JOIN warehouse w ON w.id = f.warehouse_id
                WHERE 1 = 1
                """);
        appendFlowRoleFilter(sql, role, "f.");
        sql.append("""
                ORDER BY f.create_time DESC
                LIMIT 8
                """);
        return jdbcTemplate.queryForList(sql.toString());
    }

    private int queryUnreadCount(String role, Long userId) {
        if (role == null && userId == null) {
            return 0;
        }
        return queryInt("""
                SELECT COUNT(*)
                FROM biz_notification
                WHERE COALESCE(is_read, 0) = 0
                  AND (
                      target_user_id = ?
                      OR (
                          target_user_id IS NULL
                          AND (target_role = ? OR target_role IS NULL OR target_role = '')
                      )
                  )
                """, userId, role);
    }

    private void appendFlowRoleFilter(StringBuilder sql, String role, String aliasPrefix) {
        if ("Purchasing Staff".equals(role)) {
            sql.append("  AND ").append(aliasPrefix).append("biz_type = 'PURCHASE_IN'\n");
        }
        if ("Sales Staff".equals(role)) {
            sql.append("  AND ").append(aliasPrefix).append("biz_type = 'SALE_OUT'\n");
        }
    }

    private Map<String, Object> profile(String title, String description) {
        Map<String, Object> profile = new HashMap<>();
        profile.put("title", title);
        profile.put("description", description);
        return profile;
    }

    private Map<String, Object> card(String label, Object value, String subLabel, String route, String tone) {
        Map<String, Object> card = new HashMap<>();
        card.put("label", label);
        card.put("value", value == null ? 0 : value);
        card.put("subLabel", subLabel);
        card.put("route", route);
        card.put("tone", tone);
        return card;
    }

    private Map<String, Object> amountCard(String label, Object value, String route, String subLabel) {
        Map<String, Object> card = card(label, value, subLabel, route, null);
        card.put("format", "currency");
        return card;
    }

    private int queryInt(String sql, Object... args) {
        Integer value = jdbcTemplate.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    private BigDecimal queryBigDecimal(String sql, Object... args) {
        BigDecimal value = jdbcTemplate.queryForObject(sql, BigDecimal.class, args);
        return value == null ? BigDecimal.ZERO : value;
    }
}
