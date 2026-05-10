---
docCategory: SQL 示例
businessModule: master_agent
relatedTables:
  - product
  - warehouse
  - location
  - supplier
  - customer
  - user
  - biz_notification
  - agent_trace
  - agent_trace_step
  - rag_document
  - rag_parent_chunk
keywords:
  - 商品资料SQL
  - 仓库库位SQL
  - 客户SQL
  - 供应商SQL
  - 用户SQL
  - 通知SQL
  - Agent日志SQL
  - RAG文档SQL
---

# 基础资料、通知与 Agent 日志 SQL 示例

本文件覆盖主数据、业务通知、Agent 追踪和 RAG 文档入库查询。

注意：示例中的 `:xxx` 是模板占位符。最终生成并执行的 SQL 必须替换成用户问题中的具体常量，不允许保留任何 `:xxx` 占位符。

## 1. 查询商品资料

```sql
SELECT
    p.sku_code,
    p.barcode,
    p.product_name,
    p.category_name,
    p.brand_name,
    p.spec,
    p.unit,
    p.sale_price,
    p.purchase_price,
    p.safe_stock,
    p.status
FROM product p
WHERE p.product_name LIKE CONCAT('%', :product_keyword, '%')
   OR p.sku_code = :product_keyword
   OR p.barcode = :product_keyword
ORDER BY p.status DESC, p.product_name;
```

## 2. 查询仓库及库位列表

```sql
SELECT
    w.warehouse_code,
    w.warehouse_name,
    w.warehouse_type,
    l.location_code,
    l.location_name,
    l.location_type,
    l.area_code,
    l.aisle_code,
    l.shelf_code,
    l.bin_code,
    l.allow_mixed_product,
    l.status AS location_status
FROM warehouse w
LEFT JOIN location l ON l.warehouse_id = w.id
WHERE w.status = 1
  AND (w.warehouse_name LIKE CONCAT('%', :warehouse_keyword, '%')
       OR w.warehouse_code = :warehouse_keyword)
ORDER BY w.sort_no, w.warehouse_name, l.sort_no, l.location_code;
```

## 3. 查询供应商资料

```sql
SELECT
    s.supplier_code,
    s.supplier_name,
    s.supplier_type,
    s.supplier_level,
    s.settlement_method,
    s.contact_person,
    s.contact_phone,
    s.email,
    s.status,
    s.last_supply_time
FROM supplier s
WHERE s.status = 1
  AND (s.supplier_name LIKE CONCAT('%', :supplier_keyword, '%')
       OR s.supplier_code = :supplier_keyword)
ORDER BY s.supplier_level DESC, s.supplier_name;
```

## 4. 查询客户资料

```sql
SELECT
    c.customer_code,
    c.customer_name,
    c.customer_level,
    c.industry_type,
    c.contact_person,
    c.contact_phone,
    c.email,
    c.credit_limit,
    c.status,
    c.last_order_time
FROM customer c
WHERE c.status = 1
  AND (c.customer_name LIKE CONCAT('%', :customer_keyword, '%')
       OR c.customer_code = :customer_keyword)
ORDER BY c.customer_level DESC, c.customer_name;
```

## 5. 查询业务用户列表

```sql
SELECT
    u.username,
    u.real_name,
    u.phone,
    u.email,
    u.role,
    u.status,
    u.last_login_time
FROM `user` u
WHERE u.status = 1
  AND (:role IS NULL OR u.role = :role)
ORDER BY u.role, u.real_name, u.username;
```

## 6. 查询未读业务通知

```sql
SELECT
    n.biz_type,
    n.biz_no,
    n.title,
    n.content,
    n.level,
    n.route,
    n.target_role,
    COALESCE(u.real_name, u.username) AS target_user_name,
    n.create_time
FROM biz_notification n
LEFT JOIN `user` u ON u.id = n.target_user_id
WHERE n.is_read = 0
  AND (:target_user_id IS NULL OR n.target_user_id = :target_user_id)
  AND (:target_role IS NULL OR n.target_role = :target_role)
ORDER BY n.create_time DESC
LIMIT 20;
```

## 7. 查询最近失败的 Agent 问答

```sql
SELECT
    t.id AS trace_id,
    t.user_id,
    t.route,
    t.intent,
    t.original_question,
    t.corrected_question,
    t.error_message,
    t.model_name,
    t.duration_ms,
    t.create_time
FROM agent_trace t
WHERE t.success = 0
ORDER BY t.create_time DESC
LIMIT 20;
```

## 8. 查询某次 Agent 生成和执行的 SQL

```sql
SELECT
    ts.step_no,
    ts.step_type,
    ts.action_name,
    ts.sql_text,
    ts.row_count,
    ts.success,
    ts.error_message,
    ts.duration_ms,
    ts.create_time
FROM agent_trace_step ts
WHERE ts.trace_id = :trace_id
  AND (ts.sql_text IS NOT NULL OR ts.step_type LIKE '%sql%')
ORDER BY ts.step_no;
```

## 9. 统计路由成功率和耗时

```sql
SELECT
    t.route,
    COUNT(*) AS total_count,
    SUM(CASE WHEN t.success = 1 THEN 1 ELSE 0 END) AS success_count,
    ROUND(SUM(CASE WHEN t.success = 1 THEN 1 ELSE 0 END) / COUNT(*) * 100, 2) AS success_rate_percent,
    ROUND(AVG(t.duration_ms), 2) AS avg_duration_ms
FROM agent_trace t
WHERE t.create_time >= :start_time
  AND t.create_time < :end_time
GROUP BY t.route
ORDER BY total_count DESC;
```

## 10. 查询 RAG 文档入库状态

```sql
SELECT
    d.file_name,
    d.file_type,
    d.file_size,
    d.status,
    d.error_message,
    d.parent_chunk_count,
    d.child_chunk_count,
    d.create_time,
    d.update_time
FROM rag_document d
WHERE d.file_name LIKE CONCAT('%', :file_keyword, '%')
ORDER BY d.create_time DESC;
```

## 11. 查询某文档父 chunk

```sql
SELECT
    d.file_name,
    pc.chunk_no,
    pc.title,
    pc.token_estimate,
    pc.create_time
FROM rag_parent_chunk pc
JOIN rag_document d ON d.id = pc.document_id
WHERE d.file_name = :file_name
ORDER BY pc.chunk_no;
```

## 12. 查询某用户最近会话

```sql
SELECT
    c.id AS conversation_id,
    c.title,
    c.summary,
    c.create_time,
    c.update_time
FROM agent_conversation c
WHERE c.user_id = :user_id
ORDER BY c.update_time DESC
LIMIT 10;
```
