package com.warehouse.controller;

import com.warehouse.common.Result;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE;

    @Resource
    private JdbcTemplate jdbcTemplate;

    @GetMapping("/data")
    public Result<Map<String, Object>> getDashboardData() {
        Map<String, Object> data = new HashMap<>();
        data.put("summary", buildSummary());
        data.put("todo", buildTodo());
        data.put("flowTrend", buildFlowTrend());
        data.put("warehouseStock", buildWarehouseStock());
        data.put("productStock", buildProductStock());
        data.put("recentFlows", buildRecentFlows());
        return Result.success(data);
    }

    private Map<String, Object> buildSummary() {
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
                WHERE status IN ('NEW', 'APPROVED')
                """));
        summary.put("pendingStockOut", queryInt("""
                SELECT COUNT(*) FROM stock_out
                WHERE status IN ('NEW', 'APPROVED')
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
        return summary;
    }

    private List<Map<String, Object>> buildTodo() {
        String sql = """
                SELECT '采购审核' AS type, order_no AS bizNo, status, create_time AS createTime
                FROM purchase_order
                WHERE COALESCE(is_deleted, 0) = 0 AND status = 'PENDING'
                UNION ALL
                SELECT '销售审核' AS type, order_no AS bizNo, status, create_time AS createTime
                FROM sales_order
                WHERE COALESCE(is_deleted, 0) = 0 AND status = 'PENDING'
                UNION ALL
                SELECT '入库确认' AS type, in_no AS bizNo, status, create_time AS createTime
                FROM stock_in
                WHERE status IN ('NEW', 'APPROVED')
                UNION ALL
                SELECT '出库确认' AS type, out_no AS bizNo, status, create_time AS createTime
                FROM stock_out
                WHERE status IN ('NEW', 'APPROVED')
                ORDER BY createTime DESC
                LIMIT 8
                """;
        return jdbcTemplate.queryForList(sql);
    }

    private List<Map<String, Object>> buildFlowTrend() {
        LocalDate start = LocalDate.now().minusDays(6);
        String sql = """
                SELECT DATE(create_time) AS date,
                       COALESCE(SUM(CASE WHEN change_num > 0 THEN change_num ELSE 0 END), 0) AS inbound,
                       COALESCE(SUM(CASE WHEN change_num < 0 THEN ABS(change_num) ELSE 0 END), 0) AS outbound
                FROM inventory_flow
                WHERE create_time >= DATE_SUB(CURDATE(), INTERVAL 6 DAY)
                  AND create_time < DATE_ADD(CURDATE(), INTERVAL 1 DAY)
                GROUP BY DATE(create_time)
                """;
        Map<String, Map<String, Object>> byDate = new HashMap<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql)) {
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

    private List<Map<String, Object>> buildProductStock() {
        String sql = """
                SELECT COALESCE(p.sku_code, CONCAT('SKU-', p.id)) AS skuCode,
                       COALESCE(p.product_name, CONCAT('product-', p.id)) AS productName,
                       COALESCE(SUM(COALESCE(i.stock_num, 0)), 0) AS stock
                FROM product p
                LEFT JOIN inventory i ON i.product_id = p.id
                GROUP BY p.id, p.sku_code, p.product_name
                ORDER BY stock DESC, p.id ASC
                LIMIT 8
                """;
        return jdbcTemplate.queryForList(sql);
    }

    private List<Map<String, Object>> buildRecentFlows() {
        String sql = """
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
                ORDER BY f.create_time DESC
                LIMIT 8
                """;
        return jdbcTemplate.queryForList(sql);
    }

    private int queryInt(String sql) {
        Integer value = jdbcTemplate.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }

    private BigDecimal queryBigDecimal(String sql) {
        BigDecimal value = jdbcTemplate.queryForObject(sql, BigDecimal.class);
        return value == null ? BigDecimal.ZERO : value;
    }
}
