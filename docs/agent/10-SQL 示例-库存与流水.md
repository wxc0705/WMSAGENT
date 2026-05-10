---
docCategory: SQL 示例
businessModule: inventory
relatedTables:
  - inventory
  - inventory_flow
  - product
  - warehouse
  - location
  - user
keywords:
  - 当前库存SQL
  - 可用库存SQL
  - 低库存SQL
  - 库存流水SQL
  - 库位库存SQL
  - 库存排行SQL
---

# 库存与流水 SQL 示例

所有示例均为 MySQL `SELECT` 查询。生成 SQL 时应根据用户问题替换时间范围、商品名、仓库名、库位编码、状态和分页数量。

注意：示例中的 `:xxx` 是模板占位符。最终生成并执行的 SQL 必须替换成用户问题中的具体常量，不允许保留任何 `:xxx` 占位符。

## 1. 查询某商品当前总库存

适用问法：某商品现在库存多少、某 SKU 还有多少、查一下商品库存。

```sql
SELECT
    p.product_name,
    p.sku_code,
    SUM(i.stock_num) AS total_stock,
    SUM(i.locked_num) AS total_locked,
    SUM(i.available_num) AS total_available
FROM inventory i
JOIN product p ON p.id = i.product_id
WHERE p.status = 1
  AND (p.product_name LIKE CONCAT('%', :product_keyword, '%')
       OR p.sku_code = :product_keyword
       OR p.barcode = :product_keyword)
GROUP BY p.id, p.product_name, p.sku_code;
```

## 2. 查询某仓库下各商品库存排行

适用问法：华东仓库存最多的商品、某仓库库存排行、仓库商品库存列表。

```sql
SELECT
    w.warehouse_name,
    p.product_name,
    p.sku_code,
    p.spec,
    p.unit,
    SUM(i.stock_num) AS total_stock,
    SUM(i.available_num) AS total_available
FROM inventory i
JOIN warehouse w ON w.id = i.warehouse_id
JOIN product p ON p.id = i.product_id
WHERE w.status = 1
  AND p.status = 1
  AND (w.warehouse_name LIKE CONCAT('%', :warehouse_keyword, '%')
       OR w.warehouse_code = :warehouse_keyword)
GROUP BY w.id, w.warehouse_name, p.id, p.product_name, p.sku_code, p.spec, p.unit
ORDER BY total_stock DESC
LIMIT 10;
```

## 3. 查询某商品在各仓库和库位的库存分布

适用问法：某商品在哪些仓库有库存、某 SKU 放在哪些库位、库位库存明细。

```sql
SELECT
    p.product_name,
    p.sku_code,
    w.warehouse_name,
    l.location_code,
    l.location_name,
    i.stock_num,
    i.locked_num,
    i.available_num,
    i.update_time
FROM inventory i
JOIN product p ON p.id = i.product_id
JOIN warehouse w ON w.id = i.warehouse_id
LEFT JOIN location l ON l.id = i.location_id
WHERE p.status = 1
  AND w.status = 1
  AND (p.product_name LIKE CONCAT('%', :product_keyword, '%')
       OR p.sku_code = :product_keyword
       OR p.barcode = :product_keyword)
ORDER BY w.warehouse_name, l.location_code;
```

## 4. 查询低于安全库存的商品

适用问法：哪些商品库存不足、低于安全库存的 SKU、需要补货的商品。

```sql
SELECT
    p.product_name,
    p.sku_code,
    p.safe_stock,
    SUM(i.available_num) AS total_available,
    p.safe_stock - SUM(i.available_num) AS shortage_num
FROM product p
LEFT JOIN inventory i ON i.product_id = p.id
WHERE p.status = 1
GROUP BY p.id, p.product_name, p.sku_code, p.safe_stock
HAVING SUM(COALESCE(i.available_num, 0)) < p.safe_stock
ORDER BY shortage_num DESC;
```

## 5. 查询某仓库低于安全库存的商品

适用问法：某仓库哪些商品库存不足、华东仓低库存商品。

```sql
SELECT
    w.warehouse_name,
    p.product_name,
    p.sku_code,
    p.safe_stock,
    SUM(i.available_num) AS warehouse_available,
    p.safe_stock - SUM(i.available_num) AS shortage_num
FROM inventory i
JOIN warehouse w ON w.id = i.warehouse_id
JOIN product p ON p.id = i.product_id
WHERE w.status = 1
  AND p.status = 1
  AND (w.warehouse_name LIKE CONCAT('%', :warehouse_keyword, '%')
       OR w.warehouse_code = :warehouse_keyword)
GROUP BY w.id, w.warehouse_name, p.id, p.product_name, p.sku_code, p.safe_stock
HAVING SUM(i.available_num) < p.safe_stock
ORDER BY shortage_num DESC;
```

## 6. 查询某商品最近库存流水

适用问法：某商品最近库存变动、某 SKU 最近出入库记录、库存流水。

```sql
SELECT
    f.create_time,
    f.biz_type,
    f.source_no,
    p.product_name,
    p.sku_code,
    w.warehouse_name,
    l.location_code,
    f.change_num,
    f.before_stock,
    f.after_stock,
    COALESCE(u.real_name, u.username) AS operator_name,
    f.remark
FROM inventory_flow f
JOIN product p ON p.id = f.product_id
JOIN warehouse w ON w.id = f.warehouse_id
LEFT JOIN location l ON l.id = f.location_id
LEFT JOIN `user` u ON u.id = f.operator_id
WHERE (p.product_name LIKE CONCAT('%', :product_keyword, '%')
       OR p.sku_code = :product_keyword
       OR p.barcode = :product_keyword)
ORDER BY f.create_time DESC, f.id DESC
LIMIT 20;
```

## 7. 查询某时间范围内的出库数量

适用问法：本月出库多少、最近 7 天销售出库数量、某仓库出库数量。

```sql
SELECT
    w.warehouse_name,
    p.product_name,
    p.sku_code,
    SUM(ABS(f.change_num)) AS outbound_qty
FROM inventory_flow f
JOIN product p ON p.id = f.product_id
JOIN warehouse w ON w.id = f.warehouse_id
WHERE f.biz_type IN ('SALE_OUT', 'TRANSFER_OUT', 'TAKE_LOSS')
  AND f.create_time >= :start_time
  AND f.create_time < :end_time
GROUP BY w.id, w.warehouse_name, p.id, p.product_name, p.sku_code
ORDER BY outbound_qty DESC;
```

## 8. 查询某时间范围内的入库数量

适用问法：本月入库多少、最近 7 天采购入库数量、某仓库入库数量。

```sql
SELECT
    w.warehouse_name,
    p.product_name,
    p.sku_code,
    SUM(f.change_num) AS inbound_qty
FROM inventory_flow f
JOIN product p ON p.id = f.product_id
JOIN warehouse w ON w.id = f.warehouse_id
WHERE f.biz_type IN ('PURCHASE_IN', 'TRANSFER_IN', 'TAKE_PROFIT')
  AND f.create_time >= :start_time
  AND f.create_time < :end_time
GROUP BY w.id, w.warehouse_name, p.id, p.product_name, p.sku_code
ORDER BY inbound_qty DESC;
```

## 9. 查询某单据号对应的库存流水

适用问法：这个单据造成了哪些库存变化、查某来源单号库存流水。

```sql
SELECT
    f.source_no,
    f.biz_type,
    p.product_name,
    p.sku_code,
    w.warehouse_name,
    l.location_code,
    f.change_num,
    f.before_stock,
    f.after_stock,
    COALESCE(u.real_name, u.username) AS operator_name,
    f.create_time
FROM inventory_flow f
JOIN product p ON p.id = f.product_id
JOIN warehouse w ON w.id = f.warehouse_id
LEFT JOIN location l ON l.id = f.location_id
LEFT JOIN `user` u ON u.id = f.operator_id
WHERE f.source_no = :source_no
ORDER BY f.create_time, f.id;
```

## 10. 查询空库位或无库存库位

适用问法：哪些库位没有库存、空库位列表。

```sql
SELECT
    w.warehouse_name,
    l.location_code,
    l.location_name,
    l.area_code,
    l.aisle_code,
    l.shelf_code,
    l.bin_code
FROM location l
JOIN warehouse w ON w.id = l.warehouse_id
LEFT JOIN inventory i ON i.location_id = l.id AND i.stock_num > 0
WHERE l.status = 1
  AND w.status = 1
  AND i.id IS NULL
ORDER BY w.warehouse_name, l.sort_no, l.location_code;
```
