package com.warehouse.service;

import com.warehouse.notification.BusinessNotificationPublisher;
import com.warehouse.notification.NotificationMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class InventoryAlertService {

    private static final Logger log = LoggerFactory.getLogger(InventoryAlertService.class);
    private static final DateTimeFormatter NOTIFICATION_DATE_FORMATTER =
            DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final String ALERT_OUT_OF_STOCK = "OUT_OF_STOCK";
    private static final String ALERT_LOW_STOCK = "LOW_STOCK";
    private static final String ALERT_LOCKED_RISK = "LOCKED_RISK";
    private static final Set<String> SUPPORTED_ALERT_TYPES = Set.of(
            ALERT_OUT_OF_STOCK,
            ALERT_LOW_STOCK,
            ALERT_LOCKED_RISK
    );
    private static final List<String> PURCHASING_ALERT_ROLES = List.of("Purchasing Staff", "Administrator");
    private static final List<String> WAREHOUSE_ALERT_ROLES = List.of("Warehouse Staff", "Administrator");
    private static final String ROUTE_PURCHASE = "/purchase";
    private static final String ROUTE_INVENTORY = "/inventory";

    private final NamedParameterJdbcTemplate jdbcTemplate;
    private final BusinessNotificationPublisher notificationPublisher;

    @Value("${wms.inventory-alert.scheduler-enabled}")
    private boolean schedulerEnabled;

    @Value("${wms.inventory-alert.locked-ratio-threshold}")
    private BigDecimal lockedRatioThreshold;

    @Value("${wms.inventory-alert.scan-limit}")
    private int scanLimit;

    public InventoryAlertService(NamedParameterJdbcTemplate jdbcTemplate,
                                 BusinessNotificationPublisher notificationPublisher) {
        this.jdbcTemplate = jdbcTemplate;
        this.notificationPublisher = notificationPublisher;
    }

    public List<Map<String, Object>> listAlerts(Long warehouseId, String search, String alertType, Integer limit) {
        int safeLimit = Math.max(1, Math.min(limit == null ? 100 : limit, 300));
        String normalizedType = normalizeAlertType(alertType);

        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("warehouseId", warehouseId)
                .addValue("search", blankToNull(search))
                .addValue("alertType", normalizedType)
                .addValue("lockThreshold", lockedRatioThreshold)
                .addValue("limit", safeLimit);

        List<Map<String, Object>> rows = jdbcTemplate.queryForList(alertSql(normalizedType != null), params);
        List<Map<String, Object>> alerts = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            alerts.add(enrich(row));
        }
        return alerts;
    }

    @Scheduled(
            initialDelayString = "${wms.inventory-alert.initial-delay-ms}",
            fixedDelayString = "${wms.inventory-alert.fixed-delay-ms}"
    )
    public void scanAndNotify() {
        if (!schedulerEnabled) {
            return;
        }
        try {
            for (Map<String, Object> alert : listAlerts(null, null, null, scanLimit)) {
                publishAlert(alert);
            }
        } catch (Exception e) {
            log.warn("Inventory alert scheduled scan failed", e);
        }
    }

    private void publishAlert(Map<String, Object> alert) {
        Long productId = longValue(alert.get("productId"));
        if (productId == null) {
            return;
        }

        String alertType = stringValue(alert.get("alertType"));
        NotificationMessage message = new NotificationMessage();
        message.setId("inventory-alert-" + alertType.toLowerCase(Locale.ROOT)
                + "-" + productId
                + "-" + LocalDate.now().format(NOTIFICATION_DATE_FORMATTER));
        message.setType(alertType);
        message.setTitle(stringValue(alert.get("alertTitle")));
        message.setContent(stringValue(alert.get("alertContent")));
        message.setLevel(stringValue(alert.get("alertLevel")));
        message.setBusinessType("INVENTORY_ALERT");
        message.setBusinessId(productId);
        message.setBusinessNo(stringValue(alert.get("skuCode")));
        message.setRoute(routeFor(alertType));
        message.setRoles(rolesFor(alertType));
        notificationPublisher.publishAfterCommit(message);
    }

    private Map<String, Object> enrich(Map<String, Object> row) {
        Map<String, Object> alert = new LinkedHashMap<>(row);
        String type = stringValue(row.get("alertType"));
        int stockNum = intValue(row.get("stockNum"));
        int lockedNum = intValue(row.get("lockedNum"));
        int availableNum = intValue(row.get("availableNum"));
        int safeStock = intValue(row.get("safeStock"));
        String productName = stringValue(row.get("productName"));
        String skuCode = stringValue(row.get("skuCode"));

        alert.put("alertLevel", levelFor(type));
        alert.put("alertTitle", titleFor(type));
        alert.put("alertContent", contentFor(type, skuCode, productName, stockNum, lockedNum, availableNum, safeStock));
        alert.put("suggestion", suggestionFor(type));
        return alert;
    }

    private String alertSql(boolean filterType) {
        return """
                SELECT *
                FROM (
                    SELECT scored.*,
                           CASE
                               WHEN scored.stockNum = 0 THEN 'OUT_OF_STOCK'
                               WHEN scored.safeStock > 0 AND scored.availableNum <= scored.safeStock THEN 'LOW_STOCK'
                               WHEN scored.stockNum > 0 AND scored.lockedRatio >= :lockThreshold THEN 'LOCKED_RISK'
                               ELSE 'NORMAL'
                           END AS alertType
                    FROM (
                        SELECT base.*,
                               CASE
                                   WHEN base.stockNum > 0 THEN ROUND(base.lockedNum / base.stockNum, 4)
                                   ELSE 0
                               END AS lockedRatio
                        FROM (
                            SELECT p.id AS productId,
                                   p.sku_code AS skuCode,
                                   p.product_name AS productName,
                                   COALESCE(p.safe_stock, 0) AS safeStock,
                                   COALESCE(SUM(COALESCE(i.stock_num, 0)), 0) AS stockNum,
                                   COALESCE(SUM(COALESCE(i.locked_num, 0)), 0) AS lockedNum,
                                   COALESCE(SUM(GREATEST(COALESCE(i.stock_num, 0) - COALESCE(i.locked_num, 0), 0)), 0) AS availableNum,
                                   COUNT(DISTINCT i.warehouse_id) AS warehouseCount,
                                   CASE
                                       WHEN :warehouseId IS NULL THEN '全部仓库'
                                       ELSE COALESCE(MAX(w.warehouse_name), '当前仓库')
                                   END AS warehouseName,
                                   MAX(i.update_time) AS lastUpdateTime
                            FROM product p
                            LEFT JOIN inventory i
                              ON i.product_id = p.id
                             AND (:warehouseId IS NULL OR i.warehouse_id = :warehouseId)
                            LEFT JOIN warehouse w ON w.id = i.warehouse_id
                            WHERE COALESCE(p.status, 1) = 1
                              AND (:search IS NULL
                                   OR p.product_name LIKE CONCAT('%', :search, '%')
                                   OR p.sku_code LIKE CONCAT('%', :search, '%')
                                   OR p.category_name LIKE CONCAT('%', :search, '%'))
                            GROUP BY p.id, p.sku_code, p.product_name, p.safe_stock
                        ) base
                    ) scored
                ) alerts
                WHERE alerts.alertType <> 'NORMAL'
                """ + (filterType ? " AND alerts.alertType = :alertType\n" : "") + """
                ORDER BY
                    CASE alerts.alertType
                        WHEN 'OUT_OF_STOCK' THEN 1
                        WHEN 'LOW_STOCK' THEN 2
                        WHEN 'LOCKED_RISK' THEN 3
                        ELSE 4
                    END,
                    alerts.availableNum ASC,
                    alerts.lockedRatio DESC,
                    alerts.productId ASC
                LIMIT :limit
                """;
    }

    private String normalizeAlertType(String alertType) {
        if (alertType == null || alertType.isBlank()) {
            return null;
        }
        String value = alertType.trim().toUpperCase(Locale.ROOT);
        if (SUPPORTED_ALERT_TYPES.contains(value)) {
            return value;
        }
        return null;
    }

    private String levelFor(String type) {
        return switch (type) {
            case ALERT_OUT_OF_STOCK -> "error";
            case ALERT_LOW_STOCK, ALERT_LOCKED_RISK -> "warning";
            default -> "info";
        };
    }

    private String titleFor(String type) {
        return switch (type) {
            case ALERT_OUT_OF_STOCK -> "商品断货预警";
            case ALERT_LOW_STOCK -> "低库存补货预警";
            case ALERT_LOCKED_RISK -> "锁定库存占比预警";
            default -> "库存预警";
        };
    }

    private String contentFor(String type,
                              String skuCode,
                              String productName,
                              int stockNum,
                              int lockedNum,
                              int availableNum,
                              int safeStock) {
        String product = (skuCode == null ? "" : skuCode + " / ") + productName;
        return switch (type) {
            case ALERT_OUT_OF_STOCK -> "商品 " + product + " 当前库存为 0，请尽快确认补货或调拨。";
            case ALERT_LOW_STOCK -> "商品 " + product + " 当前可用库存 " + availableNum
                    + "，低于安全库存 " + safeStock + "，请及时补货。";
            case ALERT_LOCKED_RISK -> "商品 " + product + " 当前库存 " + stockNum
                    + "，锁定库存 " + lockedNum + "，锁定占比较高，请跟进待出库业务。";
            default -> "商品 " + product + " 存在库存风险，请及时处理。";
        };
    }

    private String suggestionFor(String type) {
        return switch (type) {
            case ALERT_OUT_OF_STOCK -> "优先确认未完成采购、可调拨仓库和紧急补货需求";
            case ALERT_LOW_STOCK -> "生成补货计划，复核近30天销量和安全库存设置";
            case ALERT_LOCKED_RISK -> "检查待出库单据，释放异常锁定或推进出库确认";
            default -> "复核库存台账并安排处理";
        };
    }

    private String routeFor(String type) {
        return ALERT_LOCKED_RISK.equals(type) ? ROUTE_INVENTORY : ROUTE_PURCHASE;
    }

    private List<String> rolesFor(String type) {
        if (ALERT_LOCKED_RISK.equals(type)) {
            return WAREHOUSE_ALERT_ROLES;
        }
        return PURCHASING_ALERT_ROLES;
    }

    private String blankToNull(String value) {
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }

    private String stringValue(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private int intValue(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value == null || String.valueOf(value).isBlank()) {
            return 0;
        }
        return new BigDecimal(String.valueOf(value)).intValue();
    }

    private Long longValue(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value == null || String.valueOf(value).isBlank()) {
            return null;
        }
        return Long.valueOf(String.valueOf(value));
    }
}
