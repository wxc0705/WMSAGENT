---
docCategory: SQL 示例
businessModule: stock_operation
relatedTables:
  - stock_in
  - stock_in_item
  - stock_in_approval
  - stock_out
  - stock_out_item
  - stock_out_approval
  - inventory_transfer
  - inventory_transfer_item
  - stock_take
  - stock_take_item
  - product
  - warehouse
  - location
  - supplier
  - customer
  - user
keywords:
  - 入库单SQL
  - 出库单SQL
  - 审批SQL
  - 调拨SQL
  - 盘点SQL
  - 盘盈SQL
  - 盘亏SQL
---

# 出入库、调拨、盘点 SQL 示例

这些示例用于实际仓储作业查询。若用户问“库存是否变化”，应结合 `inventory_flow` 示例进一步核验。

注意：示例中的 `:xxx` 是模板占位符。最终生成并执行的 SQL 必须替换成用户问题中的具体常量，不允许保留任何 `:xxx` 占位符。

## 1. 查询待审批入库单

```sql
SELECT
    si.in_no,
    si.source_type,
    si.source_no,
    w.warehouse_name,
    COALESCE(s.supplier_name, si.supplier) AS supplier_name,
    si.total_num,
    si.status,
    COALESCE(creator.real_name, creator.username) AS create_user_name,
    si.create_time
FROM stock_in si
JOIN warehouse w ON w.id = si.warehouse_id
LEFT JOIN supplier s ON s.id = si.supplier_id
JOIN `user` creator ON creator.id = si.create_user
WHERE si.status = 'PENDING'
ORDER BY si.create_time DESC, si.id DESC
LIMIT 20;
```

## 2. 查询某入库单明细

```sql
SELECT
    si.in_no,
    si.source_type,
    si.source_no,
    w.warehouse_name,
    COALESCE(s.supplier_name, si.supplier) AS supplier_name,
    sii.product_name,
    sii.sku_code,
    sii.spec,
    sii.unit,
    sii.quantity,
    l.location_code,
    l.location_name,
    si.status,
    si.confirm_time
FROM stock_in si
JOIN stock_in_item sii ON sii.stock_in_id = si.id
JOIN warehouse w ON w.id = si.warehouse_id
LEFT JOIN supplier s ON s.id = si.supplier_id
LEFT JOIN location l ON l.id = sii.location_id
WHERE si.in_no = :stock_in_no
ORDER BY sii.id;
```

## 3. 查询某时间范围已完成入库数量

```sql
SELECT
    w.warehouse_name,
    sii.product_name,
    sii.sku_code,
    SUM(sii.quantity) AS inbound_qty
FROM stock_in si
JOIN stock_in_item sii ON sii.stock_in_id = si.id
JOIN warehouse w ON w.id = si.warehouse_id
WHERE si.status = 'DONE'
  AND si.confirm_time >= :start_time
  AND si.confirm_time < :end_time
GROUP BY w.id, w.warehouse_name, sii.product_id, sii.product_name, sii.sku_code
ORDER BY inbound_qty DESC;
```

## 4. 查询入库审批历史

```sql
SELECT
    si.in_no,
    sia.approval_status,
    COALESCE(u.real_name, u.username) AS approver_name,
    sia.approval_time,
    sia.approval_comment
FROM stock_in_approval sia
JOIN stock_in si ON si.id = sia.stock_in_id
JOIN `user` u ON u.id = sia.approver_id
WHERE si.in_no = :stock_in_no
ORDER BY sia.create_time, sia.id;
```

## 5. 查询待审批出库单

```sql
SELECT
    so.out_no,
    so.source_type,
    so.source_no,
    w.warehouse_name,
    COALESCE(c.customer_name, so.customer) AS customer_name,
    so.total_num,
    so.status,
    COALESCE(creator.real_name, creator.username) AS create_user_name,
    so.create_time
FROM stock_out so
JOIN warehouse w ON w.id = so.warehouse_id
LEFT JOIN customer c ON c.id = so.customer_id
JOIN `user` creator ON creator.id = so.create_user
WHERE so.status = 'PENDING'
ORDER BY so.create_time DESC, so.id DESC
LIMIT 20;
```

## 6. 查询某出库单明细

```sql
SELECT
    so.out_no,
    so.source_type,
    so.source_no,
    w.warehouse_name,
    COALESCE(c.customer_name, so.customer) AS customer_name,
    soi.product_name,
    soi.sku_code,
    soi.spec,
    soi.unit,
    soi.quantity,
    l.location_code,
    l.location_name,
    so.status,
    so.confirm_time
FROM stock_out so
JOIN stock_out_item soi ON soi.stock_out_id = so.id
JOIN warehouse w ON w.id = so.warehouse_id
LEFT JOIN customer c ON c.id = so.customer_id
LEFT JOIN location l ON l.id = soi.location_id
WHERE so.out_no = :stock_out_no
ORDER BY soi.id;
```

## 7. 查询某时间范围已完成出库数量

```sql
SELECT
    w.warehouse_name,
    soi.product_name,
    soi.sku_code,
    SUM(soi.quantity) AS outbound_qty
FROM stock_out so
JOIN stock_out_item soi ON soi.stock_out_id = so.id
JOIN warehouse w ON w.id = so.warehouse_id
WHERE so.status = 'DONE'
  AND so.confirm_time >= :start_time
  AND so.confirm_time < :end_time
GROUP BY w.id, w.warehouse_name, soi.product_id, soi.product_name, soi.sku_code
ORDER BY outbound_qty DESC;
```

## 8. 查询出库审批历史

```sql
SELECT
    so.out_no,
    soa.approval_status,
    COALESCE(u.real_name, u.username) AS approver_name,
    soa.approval_time,
    soa.approval_comment
FROM stock_out_approval soa
JOIN stock_out so ON so.id = soa.stock_out_id
JOIN `user` u ON u.id = soa.approver_id
WHERE so.out_no = :stock_out_no
ORDER BY soa.create_time, soa.id;
```

## 9. 查询某调拨单明细

```sql
SELECT
    it.transfer_no,
    it.transfer_date,
    it.status,
    iti.product_name,
    iti.sku_code,
    iti.spec,
    iti.unit,
    iti.quantity,
    from_w.warehouse_name AS from_warehouse_name,
    from_l.location_code AS from_location_code,
    to_w.warehouse_name AS to_warehouse_name,
    to_l.location_code AS to_location_code,
    COALESCE(creator.real_name, creator.username) AS create_user_name,
    COALESCE(approver.real_name, approver.username) AS approve_user_name
FROM inventory_transfer it
JOIN inventory_transfer_item iti ON iti.transfer_id = it.id
JOIN warehouse from_w ON from_w.id = iti.from_warehouse_id
LEFT JOIN location from_l ON from_l.id = iti.from_location_id
JOIN warehouse to_w ON to_w.id = iti.to_warehouse_id
LEFT JOIN location to_l ON to_l.id = iti.to_location_id
JOIN `user` creator ON creator.id = it.create_user
LEFT JOIN `user` approver ON approver.id = it.approve_user
WHERE it.transfer_no = :transfer_no
ORDER BY iti.id;
```

## 10. 查询待处理调拨单

```sql
SELECT
    it.transfer_no,
    it.transfer_date,
    it.status,
    it.total_num,
    COALESCE(creator.real_name, creator.username) AS create_user_name,
    it.create_time
FROM inventory_transfer it
JOIN `user` creator ON creator.id = it.create_user
WHERE it.status IN ('PENDING', 'APPROVED')
ORDER BY it.transfer_date DESC, it.id DESC;
```

## 11. 查询某盘点单差异明细

```sql
SELECT
    st.take_no,
    w.warehouse_name,
    p.product_name,
    p.sku_code,
    l.location_code,
    sti.system_stock,
    sti.real_stock,
    sti.diff_num,
    CASE
        WHEN sti.diff_num > 0 THEN '盘盈'
        WHEN sti.diff_num < 0 THEN '盘亏'
        ELSE '无差异'
    END AS diff_type,
    sti.remark
FROM stock_take st
JOIN stock_take_item sti ON sti.stock_take_id = st.id
JOIN warehouse w ON w.id = st.warehouse_id
JOIN product p ON p.id = sti.product_id
LEFT JOIN location l ON l.id = sti.location_id
WHERE st.take_no = :take_no
ORDER BY ABS(sti.diff_num) DESC, p.product_name;
```

## 12. 查询盘盈盘亏汇总

```sql
SELECT
    w.warehouse_name,
    SUM(CASE WHEN sti.diff_num > 0 THEN sti.diff_num ELSE 0 END) AS profit_qty,
    SUM(CASE WHEN sti.diff_num < 0 THEN ABS(sti.diff_num) ELSE 0 END) AS loss_qty,
    SUM(sti.diff_num) AS net_diff_qty
FROM stock_take st
JOIN stock_take_item sti ON sti.stock_take_id = st.id
JOIN warehouse w ON w.id = st.warehouse_id
WHERE st.status = 'CONFIRMED'
  AND st.create_time >= :start_time
  AND st.create_time < :end_time
GROUP BY w.id, w.warehouse_name
ORDER BY ABS(net_diff_qty) DESC;
```
