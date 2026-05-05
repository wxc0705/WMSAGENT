package com.warehouse.controller;

import com.warehouse.common.Result;
import com.warehouse.common.RoleNormalizer;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/reports")
public class ReportsController {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE;

    private final JdbcTemplate jdbcTemplate;

    public ReportsController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/trend")
    public Result<List<TrendData>> trend(@RequestParam(required = false) String startDate,
                                         @RequestParam(required = false) String endDate,
                                         HttpServletRequest request) {
        DateRange range = parseRange(startDate, endDate);
        ReportScope scope = reportScope(request);
        ScopePredicate predicate = flowPredicate(scope, "f");
        String sql = """
                SELECT DATE(create_time) AS stat_date,
                       COALESCE(SUM(CASE WHEN change_num > 0 THEN change_num ELSE 0 END), 0) AS inbound,
                       COALESCE(SUM(CASE WHEN change_num < 0 THEN ABS(change_num) ELSE 0 END), 0) AS outbound
                FROM inventory_flow f
                WHERE create_time >= ?
                  AND create_time < ?
                %s
                GROUP BY DATE(create_time)
                """.formatted(predicate.sql());

        Map<LocalDate, TrendData> statMap = new HashMap<>();
        List<Object> params = new ArrayList<>();
        params.add(range.beginTime());
        params.add(range.endTime());
        params.addAll(predicate.params());
        jdbcTemplate.query(sql, (rs) -> {
            LocalDate date = rs.getDate("stat_date").toLocalDate();
            statMap.put(date, new TrendData(
                    date.format(DATE_FORMATTER),
                    rs.getInt("inbound"),
                    rs.getInt("outbound")
            ));
        }, params.toArray());

        List<TrendData> result = new ArrayList<>();
        for (LocalDate date = range.start(); !date.isAfter(range.end()); date = date.plusDays(1)) {
            result.add(statMap.getOrDefault(
                    date,
                    new TrendData(date.format(DATE_FORMATTER), 0, 0)
            ));
        }
        return Result.success(result);
    }

    @GetMapping({"/warehouse", "/warehouse-flow"})
    public Result<List<WarehouseFlowData>> warehouse(@RequestParam(required = false) String startDate,
                                                     @RequestParam(required = false) String endDate,
                                                     HttpServletRequest request) {
        DateRange range = parseRange(startDate, endDate);
        ReportScope scope = reportScope(request);
        ScopePredicate predicate = flowPredicate(scope, "f");
        String sql = """
                SELECT w.id AS warehouse_id,
                       COALESCE(w.warehouse_name, CONCAT('warehouse-', w.id)) AS warehouse_name,
                       COALESCE(SUM(CASE WHEN f.change_num > 0 THEN f.change_num ELSE 0 END), 0) AS inbound,
                       COALESCE(SUM(CASE WHEN f.change_num < 0 THEN ABS(f.change_num) ELSE 0 END), 0) AS outbound,
                       COALESCE((
                           SELECT SUM(COALESCE(i.stock_num, 0))
                           FROM inventory i
                           WHERE i.warehouse_id = w.id
                       ), 0) AS current_stock
                FROM warehouse w
                LEFT JOIN inventory_flow f
                       ON f.warehouse_id = w.id
                      AND f.create_time >= ?
                      AND f.create_time < ?
                      %s
                GROUP BY w.id, w.warehouse_name
                %s
                ORDER BY (inbound + outbound) DESC, current_stock DESC, w.id ASC
                """.formatted(predicate.sql(), scope.admin() ? "" : "HAVING (inbound + outbound) > 0");

        List<Object> params = new ArrayList<>();
        params.add(range.beginTime());
        params.add(range.endTime());
        params.addAll(predicate.params());
        List<WarehouseFlowData> result = jdbcTemplate.query(sql, (rs, rowNum) -> {
            int inbound = rs.getInt("inbound");
            int outbound = rs.getInt("outbound");
            return new WarehouseFlowData(
                    rs.getLong("warehouse_id"),
                    rs.getString("warehouse_name"),
                    inbound,
                    outbound,
                    inbound - outbound,
                    rs.getInt("current_stock")
            );
        }, params.toArray());
        return Result.success(result);
    }

    @GetMapping({"/product-flow", "/product"})
    public Result<List<ProductFlowData>> productFlow(@RequestParam(required = false) String startDate,
                                                     @RequestParam(required = false) String endDate,
                                                     HttpServletRequest request) {
        DateRange range = parseRange(startDate, endDate);
        ReportScope scope = reportScope(request);
        ScopePredicate predicate = flowPredicate(scope, "f");
        String sql = """
                SELECT p.id AS product_id,
                       COALESCE(p.sku_code, CONCAT('SKU-', p.id)) AS sku_code,
                       COALESCE(p.product_name, CONCAT('product-', p.id)) AS product_name,
                       COALESCE(NULLIF(p.unit, ''), '-') AS unit,
                       COALESCE(SUM(CASE WHEN f.change_num > 0 THEN f.change_num ELSE 0 END), 0) AS inbound,
                       COALESCE(SUM(CASE WHEN f.change_num < 0 THEN ABS(f.change_num) ELSE 0 END), 0) AS outbound,
                       COALESCE((
                           SELECT SUM(COALESCE(i.stock_num, 0))
                           FROM inventory i
                           WHERE i.product_id = p.id
                       ), 0) AS current_stock
                FROM product p
                LEFT JOIN inventory_flow f
                       ON f.product_id = p.id
                      AND f.create_time >= ?
                      AND f.create_time < ?
                      %s
                GROUP BY p.id, p.sku_code, p.product_name, p.unit
                %s
                ORDER BY (inbound + outbound) DESC, current_stock DESC, p.id ASC
                """.formatted(predicate.sql(), scope.admin() ? "" : "HAVING (inbound + outbound) > 0");

        List<Object> params = new ArrayList<>();
        params.add(range.beginTime());
        params.add(range.endTime());
        params.addAll(predicate.params());
        List<ProductFlowData> result = jdbcTemplate.query(sql, (rs, rowNum) -> {
            int inbound = rs.getInt("inbound");
            int outbound = rs.getInt("outbound");
            return new ProductFlowData(
                    rs.getLong("product_id"),
                    rs.getString("sku_code"),
                    rs.getString("product_name"),
                    rs.getString("unit"),
                    inbound,
                    outbound,
                    inbound - outbound,
                    rs.getInt("current_stock")
            );
        }, params.toArray());
        return Result.success(result);
    }

    @GetMapping("/category")
    public Result<List<CategoryData>> category(HttpServletRequest request) {
        ReportScope scope = reportScope(request);
        ScopePredicate predicate = flowPredicate(scope, "f");
        String sql = """
                SELECT COALESCE(NULLIF(p.category_name, ''), '未分类') AS category,
                       COALESCE(SUM(COALESCE(i.stock_num, 0)), 0) AS stock
                FROM inventory i
                LEFT JOIN product p ON p.id = i.product_id
                WHERE COALESCE(i.stock_num, 0) > 0
                %s
                GROUP BY COALESCE(NULLIF(p.category_name, ''), '未分类')
                ORDER BY stock DESC
                """.formatted(scope.admin()
                ? ""
                : "AND EXISTS (SELECT 1 FROM inventory_flow f WHERE f.product_id = p.id " + predicate.sql() + ")");

        List<CategoryData> result = jdbcTemplate.query(sql, (rs, rowNum) -> new CategoryData(
                rs.getString("category"),
                rs.getInt("stock")
        ), predicate.params().toArray());
        return Result.success(result);
    }

    @GetMapping("/supplier")
    public Result<List<SupplierData>> supplier(HttpServletRequest request) {
        ReportScope scope = reportScope(request);
        if (!scope.admin() && !"Purchasing Staff".equals(scope.role())) {
            return Result.success(List.of());
        }
        String sql = """
                SELECT COALESCE(s.supplier_name, CONCAT('供应商ID-', po.supplier_id), '未指定供应商') AS supplier_name,
                       COALESCE(SUM(COALESCE(po.total_amount, 0)), 0) AS total_amount,
                       COUNT(*) AS order_count
                FROM purchase_order po
                LEFT JOIN supplier s ON s.id = po.supplier_id
                WHERE COALESCE(po.is_deleted, 0) = 0
                  AND po.status IN ('APPROVED', 'FINISHED')
                  %s
                GROUP BY COALESCE(s.supplier_name, CONCAT('供应商ID-', po.supplier_id), '未指定供应商')
                ORDER BY total_amount DESC
                LIMIT 10
                """.formatted(scope.admin() ? "" : "AND (po.create_user = ? OR po.apply_in_user = ? OR po.audit_user = ?)");

        List<Object> params = scope.admin()
                ? List.of()
                : List.of(scope.userId(), scope.userId(), scope.userId());
        List<SupplierData> result = jdbcTemplate.query(sql, (rs, rowNum) -> new SupplierData(
                rs.getString("supplier_name"),
                rs.getBigDecimal("total_amount"),
                rs.getInt("order_count")
        ), params.toArray());
        return Result.success(result);
    }

    private ReportScope reportScope(HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("userId");
        String role = RoleNormalizer.normalize((String) request.getAttribute("role"));
        return new ReportScope(userId, role, "Administrator".equals(role));
    }

    private ScopePredicate flowPredicate(ReportScope scope, String alias) {
        if (scope.admin()) {
            return new ScopePredicate("", List.of());
        }
        Long userId = scope.userId();
        String f = alias == null || alias.isBlank() ? "f" : alias;
        List<Object> params = new ArrayList<>();
        String sql;
        if ("Purchasing Staff".equals(scope.role())) {
            sql = """
                    AND (
                        (%s.biz_type = 'PURCHASE_IN' AND EXISTS (
                            SELECT 1
                            FROM stock_in si
                            LEFT JOIN purchase_order po ON po.id = si.source_id AND si.source_type = 'PURCHASE'
                            WHERE si.id = %s.biz_id
                              AND (si.create_user = ? OR si.approve_user = ? OR po.create_user = ? OR po.apply_in_user = ? OR po.audit_user = ?)
                        ))
                        OR (%s.biz_type = 'OTHER_IN' AND %s.operator_id = ?)
                    )
                    """.formatted(f, f, f, f);
            addUserParams(params, userId, 6);
        } else if ("Sales Staff".equals(scope.role())) {
            sql = """
                    AND (
                        (%s.biz_type = 'SALE_OUT' AND EXISTS (
                            SELECT 1
                            FROM stock_out so
                            LEFT JOIN sales_order s ON s.id = so.source_id AND so.source_type = 'SALES'
                            WHERE so.id = %s.biz_id
                              AND (so.create_user = ? OR so.approve_user = ? OR s.create_user = ? OR s.apply_out_user = ? OR s.audit_user = ?)
                        ))
                        OR (%s.biz_type = 'OTHER_OUT' AND %s.operator_id = ?)
                    )
                    """.formatted(f, f, f, f);
            addUserParams(params, userId, 6);
        } else if ("Warehouse Staff".equals(scope.role())) {
            sql = """
                    AND (
                        %s.operator_id = ?
                        OR EXISTS (SELECT 1 FROM stock_in si WHERE si.id = %s.biz_id AND (si.create_user = ? OR si.approve_user = ?))
                        OR EXISTS (SELECT 1 FROM stock_out so WHERE so.id = %s.biz_id AND (so.create_user = ? OR so.approve_user = ?))
                        OR EXISTS (SELECT 1 FROM inventory_transfer tr WHERE tr.id = %s.biz_id AND (tr.create_user = ? OR tr.approve_user = ?))
                        OR EXISTS (SELECT 1 FROM stock_take st WHERE st.id = %s.biz_id AND st.create_user = ?)
                    )
                    """.formatted(f, f, f, f, f);
            addUserParams(params, userId, 8);
        } else {
            sql = "AND " + f + ".operator_id = ?";
            params.add(userId);
        }
        return new ScopePredicate(sql, params);
    }

    private void addUserParams(List<Object> params, Long userId, int count) {
        for (int i = 0; i < count; i++) {
            params.add(userId);
        }
    }

    private DateRange parseRange(String startDate, String endDate) {
        LocalDate start = parseDate(startDate, LocalDate.now().minusDays(6));
        LocalDate end = parseDate(endDate, LocalDate.now());
        if (end.isBefore(start)) {
            LocalDate temp = start;
            start = end;
            end = temp;
        }
        return new DateRange(
                start,
                end,
                Timestamp.valueOf(start.atStartOfDay()),
                Timestamp.valueOf(end.plusDays(1).atStartOfDay())
        );
    }

    private LocalDate parseDate(String value, LocalDate fallback) {
        if (value == null || value.trim().isEmpty()) {
            return fallback;
        }
        try {
            return LocalDate.parse(value.trim(), DATE_FORMATTER);
        } catch (DateTimeParseException ignored) {
            return fallback;
        }
    }

    private record DateRange(LocalDate start, LocalDate end, Timestamp beginTime, Timestamp endTime) {
    }

    private record ReportScope(Long userId, String role, boolean admin) {
    }

    private record ScopePredicate(String sql, List<Object> params) {
    }

    public record TrendData(String date, int inbound, int outbound) {
    }

    public record WarehouseFlowData(Long warehouseId, String warehouseName, int inbound, int outbound, int net,
                                    int currentStock) {
    }

    public record ProductFlowData(Long productId, String skuCode, String productName, String unit,
                                  int inbound, int outbound, int net, int currentStock) {
    }

    public record CategoryData(String category, int stock) {
    }

    public record SupplierData(String supplierName, BigDecimal totalAmount, int orderCount) {
    }
}
