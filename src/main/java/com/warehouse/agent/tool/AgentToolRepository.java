package com.warehouse.agent.tool;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Agent 工具数据访问仓库。
 * 这里集中维护固定 SQL，工具只能调用这些受控查询，不让 AI 直接拼业务 SQL。
 */
@Repository
public class AgentToolRepository {

    private static final int DEFAULT_LIMIT = 30;

    private static final String MATCH_PRODUCT_SQL = """
            SELECT p.id
            FROM product p
            WHERE COALESCE(p.status, 1) = 1
              AND (
                    (p.product_name IS NOT NULL AND p.product_name <> '' AND INSTR(:question, p.product_name) > 0)
                 OR (p.sku_code IS NOT NULL AND p.sku_code <> '' AND INSTR(:question, p.sku_code) > 0)
                 OR (p.barcode IS NOT NULL AND p.barcode <> '' AND INSTR(:question, p.barcode) > 0)
              )
            ORDER BY CHAR_LENGTH(COALESCE(p.product_name, '')) DESC, p.id DESC
            LIMIT :limit
            """;

    private static final String PRODUCT_CANDIDATE_SQL = """
            SELECT p.id,
                   p.product_name,
                   p.sku_code,
                   p.barcode
            FROM product p
            WHERE COALESCE(p.status, 1) = 1
            ORDER BY p.id DESC
            LIMIT 500
            """;

    private static final String MATCH_WAREHOUSE_SQL = """
            SELECT w.id
            FROM warehouse w
            WHERE COALESCE(w.status, 1) = 1
              AND (
                    (w.warehouse_name IS NOT NULL AND w.warehouse_name <> '' AND INSTR(:question, w.warehouse_name) > 0)
                 OR (w.warehouse_code IS NOT NULL AND w.warehouse_code <> '' AND INSTR(:question, w.warehouse_code) > 0)
              )
            ORDER BY CHAR_LENGTH(COALESCE(w.warehouse_name, '')) DESC, w.id DESC
            LIMIT :limit
            """;

    private static final String WAREHOUSE_CANDIDATE_SQL = """
            SELECT w.id,
                   w.warehouse_name,
                   w.warehouse_code
            FROM warehouse w
            WHERE COALESCE(w.status, 1) = 1
            ORDER BY w.id DESC
            LIMIT 300
            """;

    private static final String MATCH_LOCATION_SQL = """
            SELECT l.id
            FROM location l
            WHERE (
                    (l.location_name IS NOT NULL AND l.location_name <> '' AND INSTR(:question, l.location_name) > 0)
                 OR (l.location_code IS NOT NULL AND l.location_code <> '' AND INSTR(:question, l.location_code) > 0)
              )
            ORDER BY CHAR_LENGTH(COALESCE(l.location_name, '')) DESC, l.id DESC
            LIMIT :limit
            """;

    private static final String LOCATION_CANDIDATE_SQL = """
            SELECT l.id,
                   l.location_name,
                   l.location_code
            FROM location l
            ORDER BY l.id DESC
            LIMIT 500
            """;

    private static final String MATCH_CUSTOMER_SQL = """
            SELECT c.id
            FROM customer c
            WHERE COALESCE(c.status, 1) = 1
              AND (
                    (c.customer_name IS NOT NULL AND c.customer_name <> '' AND INSTR(:question, c.customer_name) > 0)
                 OR (c.customer_code IS NOT NULL AND c.customer_code <> '' AND INSTR(:question, c.customer_code) > 0)
                 OR (c.contact_person IS NOT NULL AND c.contact_person <> '' AND INSTR(:question, c.contact_person) > 0)
                 OR (c.contact_phone IS NOT NULL AND c.contact_phone <> '' AND INSTR(:question, c.contact_phone) > 0)
              )
            ORDER BY CHAR_LENGTH(COALESCE(c.customer_name, '')) DESC, c.id DESC
            LIMIT :limit
            """;

    private static final String CUSTOMER_CANDIDATE_SQL = """
            SELECT c.id,
                   c.customer_name,
                   c.customer_code,
                   c.contact_person,
                   c.contact_phone
            FROM customer c
            WHERE COALESCE(c.status, 1) = 1
            ORDER BY c.id DESC
            LIMIT 500
            """;

    private static final String MATCH_SUPPLIER_SQL = """
            SELECT s.id
            FROM supplier s
            WHERE COALESCE(s.status, 1) = 1
              AND (
                    (s.supplier_name IS NOT NULL AND s.supplier_name <> '' AND INSTR(:question, s.supplier_name) > 0)
                 OR (s.supplier_code IS NOT NULL AND s.supplier_code <> '' AND INSTR(:question, s.supplier_code) > 0)
                 OR (s.contact_person IS NOT NULL AND s.contact_person <> '' AND INSTR(:question, s.contact_person) > 0)
                 OR (s.contact_phone IS NOT NULL AND s.contact_phone <> '' AND INSTR(:question, s.contact_phone) > 0)
              )
            ORDER BY CHAR_LENGTH(COALESCE(s.supplier_name, '')) DESC, s.id DESC
            LIMIT :limit
            """;

    private static final String SUPPLIER_CANDIDATE_SQL = """
            SELECT s.id,
                   s.supplier_name,
                   s.supplier_code,
                   s.contact_person,
                   s.contact_phone
            FROM supplier s
            WHERE COALESCE(s.status, 1) = 1
            ORDER BY s.id DESC
            LIMIT 500
            """;

    private static final String MATCH_USER_SQL = """
            SELECT u.id
            FROM user u
            WHERE COALESCE(u.status, 1) = 1
              AND (
                    (u.real_name IS NOT NULL AND u.real_name <> '' AND INSTR(:question, u.real_name) > 0)
                 OR (u.username IS NOT NULL AND u.username <> '' AND INSTR(:question, u.username) > 0)
                 OR (u.role IS NOT NULL AND u.role <> '' AND INSTR(:question, u.role) > 0)
              )
            ORDER BY CHAR_LENGTH(COALESCE(u.real_name, '')) DESC, u.id DESC
            LIMIT :limit
            """;

    private static final String USER_CANDIDATE_SQL = """
            SELECT u.id,
                   u.username,
                   u.real_name,
                   u.role
            FROM user u
            WHERE COALESCE(u.status, 1) = 1
            ORDER BY u.id DESC
            LIMIT 300
            """;

    private static final String CUSTOMER_QUERY_SQL = """
            SELECT c.id,
                   c.customer_code,
                   c.customer_name,
                   COALESCE(c.customer_level, 'C级') AS customer_level,
                   c.industry_type,
                   c.contact_person,
                   c.contact_phone,
                   c.email,
                   c.address,
                   COALESCE(c.last_order_time, so.last_order_time) AS last_order_time,
                   COALESCE(so.order_count, 0) AS order_count,
                   COALESCE(so.total_sales_amount, 0) AS total_sales_amount,
                   COALESCE(so.average_order_amount, 0) AS average_order_amount
            FROM customer c
            LEFT JOIN (
                SELECT customer_id,
                       COUNT(*) AS order_count,
                       COALESCE(SUM(total_amount), 0) AS total_sales_amount,
                       COALESCE(AVG(total_amount), 0) AS average_order_amount,
                       MAX(COALESCE(order_date, create_time)) AS last_order_time
                FROM sales_order
                WHERE is_deleted = 0
                  AND status NOT IN ('REJECTED', 'CANCELLED')
                GROUP BY customer_id
            ) so ON so.customer_id = c.id
            WHERE COALESCE(c.status, 1) = 1
              AND (:hasCustomerIds = 0 OR c.id IN (:customerIds))
            ORDER BY CASE
                         WHEN INSTR(:question, COALESCE(c.customer_name, '')) > 0
                           OR INSTR(:question, COALESCE(c.customer_code, '')) > 0 THEN 0
                         ELSE 1
                     END,
                     total_sales_amount DESC,
                     c.create_time DESC,
                     c.id DESC
            LIMIT :limit
            """;

    private static final String SUPPLIER_QUERY_SQL = """
            SELECT s.id,
                   s.supplier_code,
                   s.supplier_name,
                   COALESCE(s.supplier_type, '生产商') AS supplier_type,
                   COALESCE(s.supplier_level, 'C级') AS supplier_level,
                   COALESCE(s.settlement_method, '现结') AS settlement_method,
                   s.contact_person,
                   s.contact_phone,
                   s.email,
                   s.address,
                   COALESCE(s.last_supply_time, si.last_supply_time, po.last_purchase_time) AS last_supply_time,
                   COALESCE(po.purchase_order_count, 0) AS purchase_order_count,
                   COALESCE(po.purchase_amount, 0) AS purchase_amount
            FROM supplier s
            LEFT JOIN (
                SELECT supplier_id,
                       COUNT(*) AS purchase_order_count,
                       COALESCE(SUM(total_amount), 0) AS purchase_amount,
                       MAX(COALESCE(audit_time, expected_arrival_date, create_time)) AS last_purchase_time
                FROM purchase_order
                WHERE is_deleted = 0
                GROUP BY supplier_id
            ) po ON po.supplier_id = s.id
            LEFT JOIN (
                SELECT supplier_id,
                       MAX(COALESCE(approve_time, update_time, create_time)) AS last_supply_time
                FROM stock_in
                WHERE status = 'DONE'
                GROUP BY supplier_id
            ) si ON si.supplier_id = s.id
            WHERE COALESCE(s.status, 1) = 1
              AND (:hasSupplierIds = 0 OR s.id IN (:supplierIds))
            ORDER BY CASE
                         WHEN INSTR(:question, COALESCE(s.supplier_name, '')) > 0
                           OR INSTR(:question, COALESCE(s.supplier_code, '')) > 0 THEN 0
                         ELSE 1
                     END,
                     purchase_amount DESC,
                     s.create_time DESC,
                     s.id DESC
            LIMIT :limit
            """;

    private static final String SALES_ORDER_QUERY_SQL = """
            SELECT so.id,
                   so.order_no,
                   so.status,
                   so.out_status,
                   so.apply_out_status,
                   CASE
                       WHEN EXISTS (SELECT 1
                                    FROM inventory_transfer tr
                                    WHERE tr.status IN ('PENDING', 'APPROVED', 'PROCESSING')
                                      AND tr.remark LIKE CONCAT('销售单 ', so.order_no, ' 缺货调拨申请%')) THEN 'APPLIED'
                       WHEN EXISTS (SELECT 1
                                    FROM inventory_transfer tr
                                    WHERE tr.status = 'DONE'
                                      AND tr.remark LIKE CONCAT('销售单 ', so.order_no, ' 缺货调拨申请%')) THEN 'DONE'
                       ELSE 'NOT_APPLY'
                   END AS transfer_apply_status,
                   so.order_date,
                   so.total_amount,
                   c.customer_name,
                   w.warehouse_name,
                   cu.real_name AS create_user_name,
                   au.real_name AS audit_user_name,
                   so.audit_time,
                   item.product_summary,
                   COALESCE(item.total_quantity, 0) AS total_quantity,
                   COALESCE(item.shipped_quantity, 0) AS shipped_quantity,
                   so.create_time
            FROM sales_order so
            LEFT JOIN customer c ON c.id = so.customer_id
            LEFT JOIN warehouse w ON w.id = so.warehouse_id
            LEFT JOIN user cu ON cu.id = so.create_user
            LEFT JOIN user au ON au.id = so.audit_user
            LEFT JOIN (
                SELECT order_id,
                       GROUP_CONCAT(CONCAT(COALESCE(product_name, '未知商品'), '/', COALESCE(sku_code, ''), ' x', COALESCE(quantity, 0))
                                    ORDER BY COALESCE(sort_no, 0), id SEPARATOR '；') AS product_summary,
                       SUM(COALESCE(quantity, 0)) AS total_quantity,
                       SUM(COALESCE(shipped_qty, 0)) AS shipped_quantity
                FROM sales_order_item
                WHERE is_deleted = 0
                GROUP BY order_id
            ) item ON item.order_id = so.id
            WHERE so.is_deleted = 0
              AND (:hasCustomerIds = 0 OR so.customer_id IN (:customerIds))
              AND (:hasWarehouseIds = 0 OR so.warehouse_id IN (:warehouseIds))
              AND (:hasProductIds = 0 OR EXISTS (
                  SELECT 1
                  FROM sales_order_item product_filter
                  WHERE product_filter.order_id = so.id
                    AND product_filter.is_deleted = 0
                    AND product_filter.product_id IN (:productIds)
              ))
            ORDER BY CASE WHEN INSTR(:question, COALESCE(so.order_no, '')) > 0 THEN 0 ELSE 1 END,
                     so.create_time DESC,
                     so.id DESC
            LIMIT :limit
            """;

    private static final String STOCK_IN_QUERY_SQL = """
            SELECT si.id,
                   si.in_no,
                   si.source_type,
                   si.source_no,
                   si.status,
                   si.total_num,
                   si.supplier,
                   s.supplier_name,
                   w.warehouse_name,
                   cu.real_name AS create_user_name,
                   au.real_name AS approve_user_name,
                   si.approve_time,
                   item.product_summary,
                   COALESCE(item.total_quantity, 0) AS total_quantity,
                   si.create_time
            FROM stock_in si
            LEFT JOIN supplier s ON s.id = si.supplier_id
            LEFT JOIN warehouse w ON w.id = si.warehouse_id
            LEFT JOIN user cu ON cu.id = si.create_user
            LEFT JOIN user au ON au.id = si.approve_user
            LEFT JOIN (
                SELECT stock_in_id,
                       GROUP_CONCAT(CONCAT(COALESCE(product_name, '未知商品'), '/', COALESCE(sku_code, ''), ' x', COALESCE(quantity, 0))
                                    ORDER BY id SEPARATOR '；') AS product_summary,
                       SUM(COALESCE(quantity, 0)) AS total_quantity
                FROM stock_in_item
                GROUP BY stock_in_id
            ) item ON item.stock_in_id = si.id
            WHERE (:hasWarehouseIds = 0 OR si.warehouse_id IN (:warehouseIds))
              AND (:hasSupplierIds = 0 OR si.supplier_id IN (:supplierIds))
              AND (:hasProductIds = 0 OR EXISTS (
                  SELECT 1
                  FROM stock_in_item product_filter
                  WHERE product_filter.stock_in_id = si.id
                    AND product_filter.product_id IN (:productIds)
              ))
            ORDER BY CASE
                         WHEN INSTR(:question, COALESCE(si.in_no, '')) > 0
                           OR INSTR(:question, COALESCE(si.source_no, '')) > 0 THEN 0
                         ELSE 1
                     END,
                     si.create_time DESC,
                     si.id DESC
            LIMIT :limit
            """;

    private static final String STOCK_OUT_QUERY_SQL = """
            SELECT so.id,
                   so.out_no,
                   so.source_type,
                   so.source_no,
                   so.status,
                   so.total_num,
                   so.customer,
                   c.customer_name,
                   w.warehouse_name,
                   cu.real_name AS create_user_name,
                   au.real_name AS approve_user_name,
                   so.approve_time,
                   item.product_summary,
                   COALESCE(item.total_quantity, 0) AS total_quantity,
                   so.create_time
            FROM stock_out so
            LEFT JOIN customer c ON c.id = so.customer_id
            LEFT JOIN warehouse w ON w.id = so.warehouse_id
            LEFT JOIN user cu ON cu.id = so.create_user
            LEFT JOIN user au ON au.id = so.approve_user
            LEFT JOIN (
                SELECT stock_out_id,
                       GROUP_CONCAT(CONCAT(COALESCE(product_name, '未知商品'), '/', COALESCE(sku_code, ''), ' x', COALESCE(quantity, 0))
                                    ORDER BY id SEPARATOR '；') AS product_summary,
                       SUM(COALESCE(quantity, 0)) AS total_quantity
                FROM stock_out_item
                GROUP BY stock_out_id
            ) item ON item.stock_out_id = so.id
            WHERE (:hasWarehouseIds = 0 OR so.warehouse_id IN (:warehouseIds))
              AND (:hasCustomerIds = 0 OR so.customer_id IN (:customerIds))
              AND (:hasProductIds = 0 OR EXISTS (
                  SELECT 1
                  FROM stock_out_item product_filter
                  WHERE product_filter.stock_out_id = so.id
                    AND product_filter.product_id IN (:productIds)
              ))
            ORDER BY CASE
                         WHEN INSTR(:question, COALESCE(so.out_no, '')) > 0
                           OR INSTR(:question, COALESCE(so.source_no, '')) > 0 THEN 0
                         ELSE 1
                     END,
                     so.create_time DESC,
                     so.id DESC
            LIMIT :limit
            """;

    private static final String WAREHOUSE_LOCATION_QUERY_SQL = """
            SELECT l.id AS location_id,
                   l.location_code,
                   l.location_name,
                   l.location_type,
                   l.area_code,
                   l.aisle_code,
                   l.shelf_code,
                   l.bin_code,
                   l.sort_no,
                   l.status,
                   w.id AS warehouse_id,
                   w.warehouse_code,
                   w.warehouse_name,
                   p.id AS product_id,
                   p.product_name,
                   p.sku_code,
                   COALESCE(SUM(COALESCE(i.stock_num, 0)), 0) AS stock_num,
                   COALESCE(SUM(COALESCE(i.locked_num, 0)), 0) AS locked_num,
                   COALESCE(SUM(GREATEST(COALESCE(i.stock_num, 0) - COALESCE(i.locked_num, 0), 0)), 0) AS available_num,
                   CASE
                       WHEN COALESCE(l.status, 1) = 0 THEN '停用'
                       WHEN COALESCE(SUM(COALESCE(i.locked_num, 0)), 0) > 0 THEN '有锁定'
                       WHEN COALESCE(SUM(COALESCE(i.stock_num, 0)), 0) > 0 THEN '占用'
                       ELSE '空闲'
                   END AS occupancy_status
            FROM location l
            LEFT JOIN warehouse w ON w.id = l.warehouse_id
            LEFT JOIN inventory i ON i.location_id = l.id AND i.warehouse_id = l.warehouse_id
            LEFT JOIN product p ON p.id = i.product_id
            WHERE (:hasWarehouseIds = 0 OR l.warehouse_id IN (:warehouseIds))
              AND (:hasProductIds = 0 OR i.product_id IN (:productIds))
            GROUP BY l.id, l.location_code, l.location_name, l.location_type, l.area_code, l.aisle_code,
                     l.shelf_code, l.bin_code, l.sort_no, l.status, w.id, w.warehouse_code, w.warehouse_name,
                     p.id, p.product_name, p.sku_code
            ORDER BY CASE
                         WHEN INSTR(:question, COALESCE(l.location_code, '')) > 0
                           OR INSTR(:question, COALESCE(l.location_name, '')) > 0
                           OR INSTR(:question, COALESCE(w.warehouse_name, '')) > 0 THEN 0
                         ELSE 1
                     END,
                     w.warehouse_name ASC,
                     l.sort_no ASC,
                     l.location_code ASC,
                     p.product_name ASC
            LIMIT :limit
            """;

    private static final String INVENTORY_DETAIL_SQL = """
            SELECT p.id AS product_id,
                   p.product_name,
                   p.sku_code,
                   COALESCE(p.safe_stock, 0) AS safe_stock,
                   w.id AS warehouse_id,
                   w.warehouse_name,
                   w.warehouse_code,
                   l.id AS location_id,
                   l.location_code,
                   COALESCE(i.stock_num, 0) AS stock_num,
                   COALESCE(i.locked_num, 0) AS locked_num,
                   GREATEST(COALESCE(i.stock_num, 0) - COALESCE(i.locked_num, 0), 0) AS available_num,
                   i.update_time
            FROM product p
            LEFT JOIN inventory i ON i.product_id = p.id
            LEFT JOIN warehouse w ON w.id = i.warehouse_id
            LEFT JOIN location l ON l.id = i.location_id
            WHERE COALESCE(p.status, 1) = 1
              AND (:hasProductIds = 0 OR p.id IN (:productIds))
              AND (:hasWarehouseIds = 0 OR i.warehouse_id IN (:warehouseIds))
            ORDER BY p.product_name ASC,
                     w.warehouse_name ASC,
                     CASE WHEN l.location_code IS NULL THEN 1 ELSE 0 END,
                     l.location_code ASC
            LIMIT :limit
            """;

    private static final String INVENTORY_SUMMARY_SQL = """
            SELECT p.id AS product_id,
                   p.product_name,
                   p.sku_code,
                   COALESCE(p.safe_stock, 0) AS safe_stock,
                   COALESCE(SUM(COALESCE(i.stock_num, 0)), 0) AS stock_num,
                   COALESCE(SUM(COALESCE(i.locked_num, 0)), 0) AS locked_num,
                   COALESCE(SUM(GREATEST(COALESCE(i.stock_num, 0) - COALESCE(i.locked_num, 0), 0)), 0) AS available_num
            FROM product p
            LEFT JOIN inventory i ON i.product_id = p.id
            WHERE COALESCE(p.status, 1) = 1
              AND (:hasProductIds = 0 OR p.id IN (:productIds))
            GROUP BY p.id, p.product_name, p.sku_code, p.safe_stock
            ORDER BY available_num ASC, p.product_name ASC
            LIMIT :limit
            """;

    private static final String INVENTORY_FLOW_SQL = """
            SELECT f.id,
                   f.biz_type,
                   f.source_no,
                   p.product_name,
                   p.sku_code,
                   w.warehouse_name,
                   l.location_code,
                   f.change_num,
                   f.before_stock,
                   f.after_stock,
                   f.remark,
                   f.create_time
            FROM inventory_flow f
            LEFT JOIN product p ON p.id = f.product_id
            LEFT JOIN warehouse w ON w.id = f.warehouse_id
            LEFT JOIN location l ON l.id = f.location_id
            WHERE (:hasProductIds = 0 OR f.product_id IN (:productIds))
              AND (:hasWarehouseIds = 0 OR f.warehouse_id IN (:warehouseIds))
              AND (:hasBizTypes = 0 OR f.biz_type IN (:bizTypes))
              AND (:hasStartTime = 0 OR f.create_time >= :startTime)
            ORDER BY f.create_time DESC, f.id DESC
            LIMIT :limit
            """;

    private static final String SALES_TREND_SQL = """
            SELECT p.id AS product_id,
                   p.product_name,
                   p.sku_code,
                   COALESCE(inv.available_num, 0) AS available_num,
                   COALESCE(SUM(CASE WHEN so.create_time >= DATE_SUB(NOW(), INTERVAL 7 DAY) THEN soi.quantity ELSE 0 END), 0) AS sales_7d,
                   COALESCE(SUM(CASE WHEN so.create_time >= DATE_SUB(NOW(), INTERVAL 30 DAY) THEN soi.quantity ELSE 0 END), 0) AS sales_30d
            FROM product p
            LEFT JOIN sales_order_item soi ON soi.product_id = p.id AND soi.is_deleted = 0
            LEFT JOIN sales_order so ON so.id = soi.order_id AND so.is_deleted = 0
                 AND so.status IN ('APPROVED', 'FINISHED')
                 AND so.create_time >= DATE_SUB(NOW(), INTERVAL 30 DAY)
            LEFT JOIN (
                SELECT product_id,
                       SUM(GREATEST(COALESCE(stock_num, 0) - COALESCE(locked_num, 0), 0)) AS available_num
                FROM inventory
                GROUP BY product_id
            ) inv ON inv.product_id = p.id
            WHERE COALESCE(p.status, 1) = 1
              AND (:hasProductIds = 0 OR p.id IN (:productIds))
            GROUP BY p.id, p.product_name, p.sku_code, inv.available_num
            ORDER BY sales_7d DESC, sales_30d DESC, p.product_name ASC
            LIMIT :limit
            """;

    private static final String PURCHASE_RECORD_SQL = """
            SELECT po.id,
                   po.order_no,
                   po.status,
                   po.in_status,
                   po.create_time,
                   s.supplier_name,
                   w.warehouse_name,
                   poi.product_name,
                   poi.sku_code,
                   poi.quantity,
                   poi.received_qty
            FROM purchase_order_item poi
            JOIN purchase_order po ON po.id = poi.order_id AND po.is_deleted = 0
            LEFT JOIN supplier s ON s.id = po.supplier_id
            LEFT JOIN warehouse w ON w.id = po.warehouse_id
            WHERE poi.is_deleted = 0
              AND (:hasProductIds = 0 OR poi.product_id IN (:productIds))
            ORDER BY po.create_time DESC, po.id DESC
            LIMIT :limit
            """;

    private static final String PURCHASE_ANALYSIS_SUMMARY_SQL = """
            SELECT COUNT(DISTINCT po.id) AS order_count,
                   COALESCE(SUM(COALESCE(poi.quantity, 0)), 0) AS purchase_quantity,
                   COALESCE(SUM(COALESCE(poi.subtotal, COALESCE(poi.unit_price, 0) * COALESCE(poi.quantity, 0))), 0) AS purchase_amount
            FROM purchase_order po
            JOIN purchase_order_item poi ON poi.order_id = po.id AND poi.is_deleted = 0
            WHERE po.is_deleted = 0
              AND po.status IN ('APPROVED', 'FINISHED')
              AND COALESCE(po.order_date, po.create_time) >= :startTime
              AND COALESCE(po.order_date, po.create_time) < :endTime
            """;

    private static final String PURCHASE_ANALYSIS_PRODUCT_SQL = """
            SELECT poi.product_id,
                   poi.product_name,
                   poi.sku_code,
                   COUNT(DISTINCT po.id) AS order_count,
                   COALESCE(SUM(COALESCE(poi.quantity, 0)), 0) AS purchase_quantity,
                   COALESCE(SUM(COALESCE(poi.received_qty, 0)), 0) AS received_quantity,
                   COALESCE(SUM(COALESCE(poi.subtotal, COALESCE(poi.unit_price, 0) * COALESCE(poi.quantity, 0))), 0) AS purchase_amount,
                   MAX(COALESCE(po.order_date, po.create_time)) AS last_purchase_time
            FROM purchase_order po
            JOIN purchase_order_item poi ON poi.order_id = po.id AND poi.is_deleted = 0
            WHERE po.is_deleted = 0
              AND po.status IN ('APPROVED', 'FINISHED')
              AND COALESCE(po.order_date, po.create_time) >= :startTime
              AND COALESCE(po.order_date, po.create_time) < :endTime
            GROUP BY poi.product_id, poi.product_name, poi.sku_code
            ORDER BY purchase_amount DESC, purchase_quantity DESC, poi.product_name ASC
            LIMIT :limit
            """;

    private static final String SALES_REVENUE_SUMMARY_SQL = """
            SELECT COUNT(*) AS order_count,
                   COALESCE(SUM(COALESCE(so.total_amount, 0)), 0) AS sales_amount,
                   COALESCE(AVG(COALESCE(so.total_amount, 0)), 0) AS average_order_amount,
                   COALESCE(SUM(COALESCE(item.total_quantity, 0)), 0) AS sales_quantity
            FROM sales_order so
            LEFT JOIN (
                SELECT order_id,
                       SUM(COALESCE(quantity, 0)) AS total_quantity
                FROM sales_order_item
                WHERE is_deleted = 0
                GROUP BY order_id
            ) item ON item.order_id = so.id
            WHERE so.is_deleted = 0
              AND so.status IN ('APPROVED', 'FINISHED')
              AND COALESCE(so.order_date, so.create_time) >= :startTime
              AND COALESCE(so.order_date, so.create_time) < :endTime
            """;

    private static final String SALES_REVENUE_PRODUCT_SQL = """
            SELECT soi.product_id,
                   soi.product_name,
                   soi.sku_code,
                   COUNT(DISTINCT so.id) AS order_count,
                   COALESCE(SUM(COALESCE(soi.quantity, 0)), 0) AS sales_quantity,
                   COALESCE(SUM(COALESCE(soi.subtotal, COALESCE(soi.unit_price, 0) * COALESCE(soi.quantity, 0))), 0) AS sales_amount,
                   MAX(COALESCE(so.order_date, so.create_time)) AS last_sale_time
            FROM sales_order so
            JOIN sales_order_item soi ON soi.order_id = so.id AND soi.is_deleted = 0
            WHERE so.is_deleted = 0
              AND so.status IN ('APPROVED', 'FINISHED')
              AND COALESCE(so.order_date, so.create_time) >= :startTime
              AND COALESCE(so.order_date, so.create_time) < :endTime
            GROUP BY soi.product_id, soi.product_name, soi.sku_code
            ORDER BY sales_amount DESC, sales_quantity DESC, soi.product_name ASC
            LIMIT :limit
            """;

    private static final String SALES_REVENUE_CUSTOMER_SQL = """
            SELECT so.customer_id,
                   COALESCE(c.customer_name, '未知客户') AS customer_name,
                   COUNT(*) AS order_count,
                   COALESCE(SUM(COALESCE(so.total_amount, 0)), 0) AS sales_amount,
                   COALESCE(AVG(COALESCE(so.total_amount, 0)), 0) AS average_order_amount,
                   MAX(COALESCE(so.order_date, so.create_time)) AS last_order_time
            FROM sales_order so
            LEFT JOIN customer c ON c.id = so.customer_id
            WHERE so.is_deleted = 0
              AND so.status IN ('APPROVED', 'FINISHED')
              AND COALESCE(so.order_date, so.create_time) >= :startTime
              AND COALESCE(so.order_date, so.create_time) < :endTime
            GROUP BY so.customer_id, c.customer_name
            ORDER BY sales_amount DESC, order_count DESC, customer_name ASC
            LIMIT :limit
            """;

    private static final String TRANSFER_RECORD_SQL = """
            SELECT tr.id,
                   tr.transfer_no,
                   tr.status,
                   tr.create_time,
                   tr.remark,
                   ti.product_name,
                   ti.sku_code,
                   ti.quantity,
                   fw.warehouse_name AS from_warehouse_name,
                   tw.warehouse_name AS to_warehouse_name
            FROM inventory_transfer tr
            JOIN inventory_transfer_item ti ON ti.transfer_id = tr.id
            LEFT JOIN warehouse fw ON fw.id = ti.from_warehouse_id
            LEFT JOIN warehouse tw ON tw.id = ti.to_warehouse_id
            WHERE (:hasProductIds = 0 OR ti.product_id IN (:productIds))
              AND (:hasWarehouseIds = 0 OR ti.from_warehouse_id IN (:warehouseIds) OR ti.to_warehouse_id IN (:warehouseIds))
            ORDER BY tr.create_time DESC, tr.id DESC
            LIMIT :limit
            """;

    private static final String LOW_STOCK_ANALYSIS_SQL = """
            SELECT p.id AS product_id,
                   p.product_name,
                   p.sku_code,
                   COALESCE(p.safe_stock, 0) AS safe_stock,
                   COALESCE(SUM(COALESCE(i.stock_num, 0)), 0) AS stock_num,
                   COALESCE(SUM(COALESCE(i.locked_num, 0)), 0) AS locked_num,
                   COALESCE(SUM(GREATEST(COALESCE(i.stock_num, 0) - COALESCE(i.locked_num, 0), 0)), 0) AS available_num
            FROM product p
            LEFT JOIN inventory i ON i.product_id = p.id
            WHERE COALESCE(p.status, 1) = 1
            GROUP BY p.id, p.product_name, p.sku_code, p.safe_stock
            HAVING available_num <= safe_stock OR stock_num = 0 OR (stock_num > 0 AND locked_num / stock_num >= 0.5)
            ORDER BY available_num ASC, locked_num DESC, p.product_name ASC
            LIMIT :limit
            """;

    private static final String REPLENISHMENT_SQL = """
            SELECT p.id AS product_id,
                   p.product_name,
                   p.sku_code,
                   COALESCE(p.safe_stock, 0) AS safe_stock,
                   COALESCE(inv.stock_num, 0) AS stock_num,
                   COALESCE(inv.locked_num, 0) AS locked_num,
                   COALESCE(inv.available_num, 0) AS available_num,
                   COALESCE(sales.sales_7d, 0) AS sales_7d,
                   COALESCE(sales.sales_30d, 0) AS sales_30d
            FROM product p
            LEFT JOIN (
                SELECT product_id,
                       SUM(COALESCE(stock_num, 0)) AS stock_num,
                       SUM(COALESCE(locked_num, 0)) AS locked_num,
                       SUM(GREATEST(COALESCE(stock_num, 0) - COALESCE(locked_num, 0), 0)) AS available_num
                FROM inventory
                GROUP BY product_id
            ) inv ON inv.product_id = p.id
            LEFT JOIN (
                SELECT soi.product_id,
                       SUM(CASE WHEN so.create_time >= DATE_SUB(NOW(), INTERVAL 7 DAY) THEN soi.quantity ELSE 0 END) AS sales_7d,
                       SUM(CASE WHEN so.create_time >= DATE_SUB(NOW(), INTERVAL 30 DAY) THEN soi.quantity ELSE 0 END) AS sales_30d
                FROM sales_order_item soi
                JOIN sales_order so ON so.id = soi.order_id AND so.is_deleted = 0
                WHERE soi.is_deleted = 0
                  AND so.status IN ('APPROVED', 'FINISHED')
                  AND so.create_time >= DATE_SUB(NOW(), INTERVAL 30 DAY)
                GROUP BY soi.product_id
            ) sales ON sales.product_id = p.id
            WHERE COALESCE(p.status, 1) = 1
              AND (:hasProductIds = 0 OR p.id IN (:productIds))
              AND COALESCE(inv.available_num, 0) <= COALESCE(p.safe_stock, 0)
            ORDER BY (COALESCE(p.safe_stock, 0) - COALESCE(inv.available_num, 0)) DESC, sales_30d DESC
            LIMIT :limit
            """;

    private static final String TRANSFER_SOURCE_SQL = """
            SELECT p.id AS product_id,
                   p.product_name,
                   p.sku_code,
                   target.warehouse_name AS target_warehouse_name,
                   COALESCE(target_inv.available_num, 0) AS target_available_num,
                   fw.id AS from_warehouse_id,
                   fw.warehouse_name AS from_warehouse_name,
                   l.location_code AS from_location_code,
                   GREATEST(COALESCE(i.stock_num, 0) - COALESCE(i.locked_num, 0), 0) AS transferable_num,
                   COALESCE(p.safe_stock, 0) AS safe_stock
            FROM product p
            JOIN warehouse target ON target.id IN (:targetWarehouseIds)
            LEFT JOIN (
                SELECT product_id, warehouse_id,
                       SUM(GREATEST(COALESCE(stock_num, 0) - COALESCE(locked_num, 0), 0)) AS available_num
                FROM inventory
                GROUP BY product_id, warehouse_id
            ) target_inv ON target_inv.product_id = p.id AND target_inv.warehouse_id = target.id
            JOIN inventory i ON i.product_id = p.id AND i.warehouse_id <> target.id
            JOIN warehouse fw ON fw.id = i.warehouse_id AND COALESCE(fw.status, 1) = 1
            LEFT JOIN location l ON l.id = i.location_id
            WHERE p.id IN (:productIds)
              AND GREATEST(COALESCE(i.stock_num, 0) - COALESCE(i.locked_num, 0), 0) > 0
            ORDER BY transferable_num DESC, fw.warehouse_name ASC
            LIMIT :limit
            """;

    private static final String SLOW_MOVING_PRODUCT_SQL = """
            SELECT p.id AS product_id,
                   p.product_name,
                   p.sku_code,
                   COALESCE(inv.stock_num, 0) AS stock_num,
                   COALESCE(inv.locked_num, 0) AS locked_num,
                   COALESCE(inv.available_num, 0) AS available_num,
                   COALESCE(sales.sales_30d, 0) AS sales_30d,
                   sales.last_sale_time
            FROM product p
            LEFT JOIN (
                SELECT product_id,
                       SUM(COALESCE(stock_num, 0)) AS stock_num,
                       SUM(COALESCE(locked_num, 0)) AS locked_num,
                       SUM(GREATEST(COALESCE(stock_num, 0) - COALESCE(locked_num, 0), 0)) AS available_num
                FROM inventory
                GROUP BY product_id
            ) inv ON inv.product_id = p.id
            LEFT JOIN (
                SELECT soi.product_id,
                       SUM(CASE WHEN so.create_time >= DATE_SUB(NOW(), INTERVAL 30 DAY) THEN soi.quantity ELSE 0 END) AS sales_30d,
                       MAX(so.create_time) AS last_sale_time
                FROM sales_order_item soi
                JOIN sales_order so ON so.id = soi.order_id AND so.is_deleted = 0
                WHERE soi.is_deleted = 0
                  AND so.status IN ('APPROVED', 'FINISHED')
                GROUP BY soi.product_id
            ) sales ON sales.product_id = p.id
            WHERE COALESCE(p.status, 1) = 1
              AND COALESCE(inv.available_num, 0) > 0
              AND COALESCE(sales.sales_30d, 0) = 0
            ORDER BY available_num DESC, p.product_name ASC
            LIMIT :limit
            """;

    private static final String HOT_PRODUCT_SQL = """
            SELECT p.id AS product_id,
                   p.product_name,
                   p.sku_code,
                   COALESCE(inv.available_num, 0) AS available_num,
                   COALESCE(sales.sales_7d, 0) AS sales_7d,
                   COALESCE(sales.sales_30d, 0) AS sales_30d
            FROM product p
            LEFT JOIN (
                SELECT product_id,
                       SUM(GREATEST(COALESCE(stock_num, 0) - COALESCE(locked_num, 0), 0)) AS available_num
                FROM inventory
                GROUP BY product_id
            ) inv ON inv.product_id = p.id
            LEFT JOIN (
                SELECT soi.product_id,
                       SUM(CASE WHEN so.create_time >= DATE_SUB(NOW(), INTERVAL 7 DAY) THEN soi.quantity ELSE 0 END) AS sales_7d,
                       SUM(CASE WHEN so.create_time >= DATE_SUB(NOW(), INTERVAL 30 DAY) THEN soi.quantity ELSE 0 END) AS sales_30d
                FROM sales_order_item soi
                JOIN sales_order so ON so.id = soi.order_id AND so.is_deleted = 0
                WHERE soi.is_deleted = 0
                  AND so.status IN ('APPROVED', 'FINISHED')
                  AND so.create_time >= DATE_SUB(NOW(), INTERVAL 30 DAY)
                GROUP BY soi.product_id
            ) sales ON sales.product_id = p.id
            WHERE COALESCE(p.status, 1) = 1
              AND COALESCE(sales.sales_30d, 0) > 0
            ORDER BY sales_7d DESC, sales_30d DESC, available_num ASC, p.product_name ASC
            LIMIT :limit
            """;

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public AgentToolRepository(NamedParameterJdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<Long> matchProductIds(String question, int limit) {
        List<Long> exactIds = jdbcTemplate.queryForList(MATCH_PRODUCT_SQL, params(question, limit), Long.class);
        if (!exactIds.isEmpty()) {
            return exactIds;
        }
        List<Map<String, Object>> candidates = normalizeRows(jdbcTemplate.queryForList(PRODUCT_CANDIDATE_SQL, Map.of()));
        return fuzzyMatchIds(question, candidates, limit, "productName", "skuCode", "barcode");
    }

    public List<Long> matchWarehouseIds(String question, int limit) {
        List<Long> exactIds = jdbcTemplate.queryForList(MATCH_WAREHOUSE_SQL, params(question, limit), Long.class);
        if (!exactIds.isEmpty()) {
            return exactIds;
        }
        List<Map<String, Object>> candidates = normalizeRows(jdbcTemplate.queryForList(WAREHOUSE_CANDIDATE_SQL, Map.of()));
        return fuzzyMatchIds(question, candidates, limit, "warehouseName", "warehouseCode");
    }

    public List<Long> matchLocationIds(String question, int limit) {
        List<Long> exactIds = jdbcTemplate.queryForList(MATCH_LOCATION_SQL, params(question, limit), Long.class);
        if (!exactIds.isEmpty()) {
            return exactIds;
        }
        List<Map<String, Object>> candidates = normalizeRows(jdbcTemplate.queryForList(LOCATION_CANDIDATE_SQL, Map.of()));
        return fuzzyMatchIds(question, candidates, limit, "locationName", "locationCode");
    }

    public List<Long> matchCustomerIds(String question, int limit) {
        List<Long> exactIds = jdbcTemplate.queryForList(MATCH_CUSTOMER_SQL, params(question, limit), Long.class);
        if (!exactIds.isEmpty()) {
            return exactIds;
        }
        List<Map<String, Object>> candidates = normalizeRows(jdbcTemplate.queryForList(CUSTOMER_CANDIDATE_SQL, Map.of()));
        return fuzzyMatchIds(question, candidates, limit, "customerName", "customerCode", "contactPerson", "contactPhone");
    }

    public List<Long> matchSupplierIds(String question, int limit) {
        List<Long> exactIds = jdbcTemplate.queryForList(MATCH_SUPPLIER_SQL, params(question, limit), Long.class);
        if (!exactIds.isEmpty()) {
            return exactIds;
        }
        List<Map<String, Object>> candidates = normalizeRows(jdbcTemplate.queryForList(SUPPLIER_CANDIDATE_SQL, Map.of()));
        return fuzzyMatchIds(question, candidates, limit, "supplierName", "supplierCode", "contactPerson", "contactPhone");
    }

    public List<Long> matchUserIds(String question, int limit) {
        List<Long> exactIds = jdbcTemplate.queryForList(MATCH_USER_SQL, params(question, limit), Long.class);
        if (!exactIds.isEmpty()) {
            return exactIds;
        }
        List<Map<String, Object>> candidates = normalizeRows(jdbcTemplate.queryForList(USER_CANDIDATE_SQL, Map.of()));
        return fuzzyMatchIds(question, candidates, limit, "realName", "username", "role");
    }

    public List<Map<String, Object>> queryCustomers(List<Long> customerIds, String question, int limit) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("question", question == null ? "" : question)
                .addValue("customerIds", safeIds(customerIds))
                .addValue("hasCustomerIds", hasIds(customerIds) ? 1 : 0)
                .addValue("limit", Math.max(1, limit));
        return normalizeRows(jdbcTemplate.queryForList(CUSTOMER_QUERY_SQL, params));
    }

    public List<Map<String, Object>> querySuppliers(List<Long> supplierIds, String question, int limit) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("question", question == null ? "" : question)
                .addValue("supplierIds", safeIds(supplierIds))
                .addValue("hasSupplierIds", hasIds(supplierIds) ? 1 : 0)
                .addValue("limit", Math.max(1, limit));
        return normalizeRows(jdbcTemplate.queryForList(SUPPLIER_QUERY_SQL, params));
    }

    public List<Map<String, Object>> querySalesOrders(List<Long> customerIds,
                                                      List<Long> productIds,
                                                      List<Long> warehouseIds,
                                                      String question,
                                                      int limit) {
        MapSqlParameterSource params = relationParams(customerIds, productIds, warehouseIds, List.of(), question, limit);
        return normalizeRows(jdbcTemplate.queryForList(SALES_ORDER_QUERY_SQL, params));
    }

    public List<Map<String, Object>> queryStockInRecords(List<Long> supplierIds,
                                                         List<Long> productIds,
                                                         List<Long> warehouseIds,
                                                         String question,
                                                         int limit) {
        MapSqlParameterSource params = relationParams(List.of(), productIds, warehouseIds, supplierIds, question, limit);
        return normalizeRows(jdbcTemplate.queryForList(STOCK_IN_QUERY_SQL, params));
    }

    public List<Map<String, Object>> queryStockOutRecords(List<Long> customerIds,
                                                          List<Long> productIds,
                                                          List<Long> warehouseIds,
                                                          String question,
                                                          int limit) {
        MapSqlParameterSource params = relationParams(customerIds, productIds, warehouseIds, List.of(), question, limit);
        return normalizeRows(jdbcTemplate.queryForList(STOCK_OUT_QUERY_SQL, params));
    }

    public List<Map<String, Object>> queryWarehouseLocations(List<Long> productIds,
                                                             List<Long> warehouseIds,
                                                             String question,
                                                             int limit) {
        MapSqlParameterSource params = scopedParams(productIds, warehouseIds, limit)
                .addValue("question", question == null ? "" : question);
        return normalizeRows(jdbcTemplate.queryForList(WAREHOUSE_LOCATION_QUERY_SQL, params));
    }

    public List<Map<String, Object>> queryInventoryDetail(List<Long> productIds, List<Long> warehouseIds, int limit) {
        return normalizeRows(jdbcTemplate.queryForList(INVENTORY_DETAIL_SQL, scopedParams(productIds, warehouseIds, limit)));
    }

    public List<Map<String, Object>> queryInventorySummary(List<Long> productIds, int limit) {
        MapSqlParameterSource params = productParams(productIds, limit);
        return normalizeRows(jdbcTemplate.queryForList(INVENTORY_SUMMARY_SQL, params));
    }

    public List<Map<String, Object>> queryInventoryFlow(List<Long> productIds, List<Long> warehouseIds, int limit) {
        return queryInventoryFlow(productIds, warehouseIds, List.of(), null, limit);
    }

    public List<Map<String, Object>> queryInventoryFlow(List<Long> productIds,
                                                        List<Long> warehouseIds,
                                                        List<String> bizTypes,
                                                        Integer recentDays,
                                                        int limit) {
        MapSqlParameterSource params = scopedParams(productIds, warehouseIds, limit);
        boolean hasBizTypes = bizTypes != null && !bizTypes.isEmpty();
        boolean hasStartTime = recentDays != null && recentDays > 0;
        params.addValue("bizTypes", hasBizTypes ? bizTypes : List.of("__none__"));
        params.addValue("hasBizTypes", hasBizTypes ? 1 : 0);
        params.addValue("startTime", hasStartTime ? LocalDateTime.now().minusDays(recentDays) : LocalDateTime.now());
        params.addValue("hasStartTime", hasStartTime ? 1 : 0);
        return normalizeRows(jdbcTemplate.queryForList(INVENTORY_FLOW_SQL, params));
    }

    public List<Map<String, Object>> querySalesTrend(List<Long> productIds, int limit) {
        return normalizeRows(jdbcTemplate.queryForList(SALES_TREND_SQL, productParams(productIds, limit)));
    }

    public List<Map<String, Object>> queryPurchaseRecords(List<Long> productIds, int limit) {
        return normalizeRows(jdbcTemplate.queryForList(PURCHASE_RECORD_SQL, productParams(productIds, limit)));
    }

    public Map<String, Object> queryPurchaseAnalysisSummary(LocalDateTime startTime, LocalDateTime endTime) {
        return normalizeRow(jdbcTemplate.queryForMap(PURCHASE_ANALYSIS_SUMMARY_SQL, periodParams(startTime, endTime, DEFAULT_LIMIT)));
    }

    public List<Map<String, Object>> queryPurchaseAnalysisProducts(LocalDateTime startTime, LocalDateTime endTime, int limit) {
        return normalizeRows(jdbcTemplate.queryForList(PURCHASE_ANALYSIS_PRODUCT_SQL, periodParams(startTime, endTime, limit)));
    }

    public Map<String, Object> querySalesRevenueSummary(LocalDateTime startTime, LocalDateTime endTime) {
        return normalizeRow(jdbcTemplate.queryForMap(SALES_REVENUE_SUMMARY_SQL, periodParams(startTime, endTime, DEFAULT_LIMIT)));
    }

    public List<Map<String, Object>> querySalesRevenueProducts(LocalDateTime startTime, LocalDateTime endTime, int limit) {
        return normalizeRows(jdbcTemplate.queryForList(SALES_REVENUE_PRODUCT_SQL, periodParams(startTime, endTime, limit)));
    }

    public List<Map<String, Object>> querySalesRevenueCustomers(LocalDateTime startTime, LocalDateTime endTime, int limit) {
        return normalizeRows(jdbcTemplate.queryForList(SALES_REVENUE_CUSTOMER_SQL, periodParams(startTime, endTime, limit)));
    }

    public List<Map<String, Object>> queryTransferRecords(List<Long> productIds, List<Long> warehouseIds, int limit) {
        return normalizeRows(jdbcTemplate.queryForList(TRANSFER_RECORD_SQL, scopedParams(productIds, warehouseIds, limit)));
    }

    public List<Map<String, Object>> queryInventoryAnomalies(int limit) {
        return normalizeRows(jdbcTemplate.queryForList(LOW_STOCK_ANALYSIS_SQL, new MapSqlParameterSource("limit", limit)));
    }

    public List<Map<String, Object>> queryReplenishmentAdvice(List<Long> productIds, int limit) {
        return normalizeRows(jdbcTemplate.queryForList(REPLENISHMENT_SQL, productParams(productIds, limit)));
    }

    public List<Map<String, Object>> queryTransferAdviceSources(List<Long> productIds, List<Long> warehouseIds, int limit) {
        if (productIds == null || productIds.isEmpty() || warehouseIds == null || warehouseIds.isEmpty()) {
            return List.of();
        }
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("productIds", productIds)
                .addValue("targetWarehouseIds", warehouseIds)
                .addValue("limit", limit);
        return normalizeRows(jdbcTemplate.queryForList(TRANSFER_SOURCE_SQL, params));
    }

    public List<Map<String, Object>> querySlowMovingProducts(int limit) {
        return normalizeRows(jdbcTemplate.queryForList(SLOW_MOVING_PRODUCT_SQL, new MapSqlParameterSource("limit", limit)));
    }

    public List<Map<String, Object>> queryHotProducts(int limit) {
        return normalizeRows(jdbcTemplate.queryForList(HOT_PRODUCT_SQL, new MapSqlParameterSource("limit", limit)));
    }

    public int intValue(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value == null || String.valueOf(value).isBlank()) {
            return 0;
        }
        return new BigDecimal(String.valueOf(value)).setScale(0, RoundingMode.HALF_UP).intValue();
    }

    public String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private MapSqlParameterSource params(String question, int limit) {
        return new MapSqlParameterSource()
                .addValue("question", question == null ? "" : question)
                .addValue("limit", Math.max(1, limit));
    }

    private MapSqlParameterSource productParams(List<Long> productIds, int limit) {
        boolean hasProductIds = productIds != null && !productIds.isEmpty();
        return new MapSqlParameterSource()
                .addValue("productIds", hasProductIds ? productIds : List.of(-1L))
                .addValue("hasProductIds", hasProductIds ? 1 : 0)
                .addValue("limit", Math.max(1, limit));
    }

    private MapSqlParameterSource periodParams(LocalDateTime startTime, LocalDateTime endTime, int limit) {
        return new MapSqlParameterSource()
                .addValue("startTime", startTime)
                .addValue("endTime", endTime)
                .addValue("limit", Math.max(1, limit));
    }

    private MapSqlParameterSource scopedParams(List<Long> productIds, List<Long> warehouseIds, int limit) {
        boolean hasProductIds = productIds != null && !productIds.isEmpty();
        boolean hasWarehouseIds = warehouseIds != null && !warehouseIds.isEmpty();
        return new MapSqlParameterSource()
                .addValue("productIds", hasProductIds ? productIds : List.of(-1L))
                .addValue("warehouseIds", hasWarehouseIds ? warehouseIds : List.of(-1L))
                .addValue("hasProductIds", hasProductIds ? 1 : 0)
                .addValue("hasWarehouseIds", hasWarehouseIds ? 1 : 0)
                .addValue("limit", Math.max(1, limit));
    }

    private MapSqlParameterSource relationParams(List<Long> customerIds,
                                                 List<Long> productIds,
                                                 List<Long> warehouseIds,
                                                 List<Long> supplierIds,
                                                 String question,
                                                 int limit) {
        return new MapSqlParameterSource()
                .addValue("question", question == null ? "" : question)
                .addValue("customerIds", safeIds(customerIds))
                .addValue("productIds", safeIds(productIds))
                .addValue("warehouseIds", safeIds(warehouseIds))
                .addValue("supplierIds", safeIds(supplierIds))
                .addValue("hasCustomerIds", hasIds(customerIds) ? 1 : 0)
                .addValue("hasProductIds", hasIds(productIds) ? 1 : 0)
                .addValue("hasWarehouseIds", hasIds(warehouseIds) ? 1 : 0)
                .addValue("hasSupplierIds", hasIds(supplierIds) ? 1 : 0)
                .addValue("limit", Math.max(1, limit));
    }

    private boolean hasIds(List<Long> ids) {
        return ids != null && !ids.isEmpty();
    }

    private List<Long> safeIds(List<Long> ids) {
        return hasIds(ids) ? ids : List.of(-1L);
    }

    private List<Map<String, Object>> normalizeRows(List<Map<String, Object>> rows) {
        return rows.stream().map(row -> {
            Map<String, Object> normalized = new LinkedHashMap<>();
            row.forEach((key, value) -> normalized.put(toCamelCase(key), value));
            return normalized;
        }).toList();
    }

    private Map<String, Object> normalizeRow(Map<String, Object> row) {
        Map<String, Object> normalized = new LinkedHashMap<>();
        row.forEach((key, value) -> normalized.put(toCamelCase(key), value));
        return normalized;
    }

    private List<Long> fuzzyMatchIds(String question, List<Map<String, Object>> candidates, int limit, String... fields) {
        String normalizedQuestion = normalizeForFuzzy(question);
        if (normalizedQuestion.length() < 2 || candidates == null || candidates.isEmpty()) {
            return List.of();
        }

        List<MatchScore> scores = new ArrayList<>();
        for (Map<String, Object> candidate : candidates) {
            Long id = longValue(candidate.get("id"));
            if (id == null) {
                continue;
            }
            int bestScore = Integer.MAX_VALUE;
            for (String field : fields) {
                String candidateText = normalizeForFuzzy(candidate.get(field));
                if (candidateText.length() < 2) {
                    continue;
                }
                int score = bestFuzzyDistance(normalizedQuestion, candidateText);
                int threshold = fuzzyThreshold(candidateText.length());
                if (score <= threshold) {
                    bestScore = Math.min(bestScore, score);
                }
            }
            if (bestScore < Integer.MAX_VALUE) {
                scores.add(new MatchScore(id, bestScore));
            }
        }

        return scores.stream()
                .sorted(Comparator.comparingInt(MatchScore::score).thenComparing(Comparator.comparing(MatchScore::id).reversed()))
                .limit(Math.max(1, limit))
                .map(MatchScore::id)
                .toList();
    }

    private int bestFuzzyDistance(String question, String candidate) {
        if (question.contains(candidate) || candidate.contains(question)) {
            return 0;
        }
        int length = candidate.length();
        int min = levenshtein(question, candidate);
        int startMin = Math.max(0, length - 1);
        int startMax = Math.min(question.length(), length + 1);
        for (int size = startMin; size <= startMax; size++) {
            if (size <= 0 || size > question.length()) {
                continue;
            }
            for (int index = 0; index + size <= question.length(); index++) {
                String window = question.substring(index, index + size);
                min = Math.min(min, levenshtein(window, candidate));
            }
        }
        return min;
    }

    private int fuzzyThreshold(int length) {
        if (length <= 3) {
            return 1;
        }
        if (length <= 6) {
            return 2;
        }
        return 3;
    }

    private int levenshtein(String left, String right) {
        int[] previous = new int[right.length() + 1];
        int[] current = new int[right.length() + 1];
        for (int j = 0; j <= right.length(); j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= left.length(); i++) {
            current[0] = i;
            for (int j = 1; j <= right.length(); j++) {
                int cost = left.charAt(i - 1) == right.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(
                        Math.min(current[j - 1] + 1, previous[j] + 1),
                        previous[j - 1] + cost
                );
            }
            int[] temp = previous;
            previous = current;
            current = temp;
        }
        return previous[right.length()];
    }

    private String normalizeForFuzzy(Object value) {
        if (value == null) {
            return "";
        }
        return String.valueOf(value)
                .trim()
                .toLowerCase()
                .replaceAll("[\\s,，。.!！?？:：;；/\\\\_-]+", "");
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

    private String toCamelCase(String key) {
        StringBuilder builder = new StringBuilder();
        boolean upperNext = false;
        for (char ch : key.toCharArray()) {
            if (ch == '_') {
                upperNext = true;
            } else if (upperNext) {
                builder.append(Character.toUpperCase(ch));
                upperNext = false;
            } else {
                builder.append(ch);
            }
        }
        return builder.toString();
    }

    private record MatchScore(Long id, int score) {
    }
}
