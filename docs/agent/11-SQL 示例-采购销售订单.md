---
docCategory: SQL 示例
businessModule: purchase_sales
relatedTables:
  - purchase_order
  - purchase_order_item
  - sales_order
  - sales_order_item
  - supplier
  - customer
  - warehouse
  - product
  - user
keywords:
  - 采购订单SQL
  - 销售订单SQL
  - 订单明细SQL
  - 待入库SQL
  - 待出库SQL
  - 采购金额SQL
  - 销售金额SQL
---

# 采购与销售订单 SQL 示例

订单表用于查询申请、审批、金额和订单进度。实际库存变化请结合入库、出库或库存流水示例。

注意：示例中的 `:xxx` 是模板占位符。最终生成并执行的 SQL 必须替换成用户问题中的具体常量，不允许保留任何 `:xxx` 占位符。

## 1. 查询待审批采购订单

适用问法：待审批采购单有哪些、采购待审核列表。

```sql
SELECT
    po.order_no,
    s.supplier_name,
    w.warehouse_name,
    po.order_date,
    po.expected_arrival_date,
    po.total_amount,
    po.status,
    COALESCE(creator.real_name, creator.username) AS create_user_name
FROM purchase_order po
JOIN supplier s ON s.id = po.supplier_id
JOIN warehouse w ON w.id = po.warehouse_id
JOIN `user` creator ON creator.id = po.create_user
WHERE po.is_deleted = 0
  AND po.status = 'PENDING'
ORDER BY po.order_date DESC, po.id DESC
LIMIT 20;
```

## 2. 查询某采购单明细

适用问法：某采购单采购了哪些商品、采购单详情。

```sql
SELECT
    po.order_no,
    s.supplier_name,
    w.warehouse_name,
    po.status,
    po.in_status,
    poi.product_name,
    poi.sku_code,
    poi.spec,
    poi.unit,
    poi.quantity,
    poi.received_qty,
    poi.quantity - poi.received_qty AS pending_in_qty,
    poi.unit_price,
    poi.subtotal
FROM purchase_order po
JOIN purchase_order_item poi ON poi.order_id = po.id
JOIN supplier s ON s.id = po.supplier_id
JOIN warehouse w ON w.id = po.warehouse_id
WHERE po.is_deleted = 0
  AND poi.is_deleted = 0
  AND po.order_no = :purchase_order_no
ORDER BY poi.sort_no, poi.id;
```

## 3. 查询未完成入库的采购订单

适用问法：哪些采购单还没入库、部分入库采购单、待入库采购订单。

```sql
SELECT
    po.order_no,
    s.supplier_name,
    w.warehouse_name,
    po.order_date,
    po.expected_arrival_date,
    po.status,
    po.in_status,
    SUM(poi.quantity) AS purchase_qty,
    SUM(poi.received_qty) AS received_qty,
    SUM(poi.quantity - poi.received_qty) AS pending_in_qty
FROM purchase_order po
JOIN purchase_order_item poi ON poi.order_id = po.id
JOIN supplier s ON s.id = po.supplier_id
JOIN warehouse w ON w.id = po.warehouse_id
WHERE po.is_deleted = 0
  AND poi.is_deleted = 0
  AND po.status IN ('APPROVED', 'FINISHED')
  AND po.in_status IN ('NOT_IN', 'PART_IN')
GROUP BY po.id, po.order_no, s.supplier_name, w.warehouse_name, po.order_date,
         po.expected_arrival_date, po.status, po.in_status
ORDER BY po.expected_arrival_date ASC, po.order_date DESC;
```

## 4. 统计供应商采购金额排行

适用问法：本月供应商采购金额排行、采购额最多的供应商。

```sql
SELECT
    s.supplier_name,
    COUNT(DISTINCT po.id) AS order_count,
    SUM(po.total_amount) AS total_purchase_amount
FROM purchase_order po
JOIN supplier s ON s.id = po.supplier_id
WHERE po.is_deleted = 0
  AND po.status <> 'CANCELLED'
  AND po.order_date >= :start_time
  AND po.order_date < :end_time
GROUP BY s.id, s.supplier_name
ORDER BY total_purchase_amount DESC
LIMIT 10;
```

## 5. 查询待审批销售订单

适用问法：待审批销售单有哪些、销售待审核列表。

```sql
SELECT
    so.order_no,
    c.customer_name,
    w.warehouse_name,
    so.order_date,
    so.total_amount,
    so.status,
    so.out_status,
    COALESCE(creator.real_name, creator.username) AS create_user_name
FROM sales_order so
JOIN customer c ON c.id = so.customer_id
JOIN warehouse w ON w.id = so.warehouse_id
JOIN `user` creator ON creator.id = so.create_user
WHERE so.is_deleted = 0
  AND so.status = 'PENDING'
ORDER BY so.order_date DESC, so.id DESC
LIMIT 20;
```

## 6. 查询某销售单明细

适用问法：某销售单卖了哪些商品、销售单详情。

```sql
SELECT
    so.order_no,
    c.customer_name,
    w.warehouse_name,
    so.status,
    so.out_status,
    soi.product_name,
    soi.sku_code,
    soi.spec,
    soi.unit,
    soi.quantity,
    soi.shipped_qty,
    soi.quantity - soi.shipped_qty AS pending_out_qty,
    soi.unit_price,
    soi.subtotal
FROM sales_order so
JOIN sales_order_item soi ON soi.order_id = so.id
JOIN customer c ON c.id = so.customer_id
JOIN warehouse w ON w.id = so.warehouse_id
WHERE so.is_deleted = 0
  AND soi.is_deleted = 0
  AND so.order_no = :sales_order_no
ORDER BY soi.sort_no, soi.id;
```

## 7. 查询未完成出库的销售订单

适用问法：哪些销售单还没出库、部分出库销售单、待出库订单。

```sql
SELECT
    so.order_no,
    c.customer_name,
    w.warehouse_name,
    so.order_date,
    so.status,
    so.out_status,
    SUM(soi.quantity) AS sales_qty,
    SUM(soi.shipped_qty) AS shipped_qty,
    SUM(soi.quantity - soi.shipped_qty) AS pending_out_qty
FROM sales_order so
JOIN sales_order_item soi ON soi.order_id = so.id
JOIN customer c ON c.id = so.customer_id
JOIN warehouse w ON w.id = so.warehouse_id
WHERE so.is_deleted = 0
  AND soi.is_deleted = 0
  AND so.status IN ('APPROVED', 'FINISHED')
  AND so.out_status IN ('NOT_OUT', 'PART_OUT')
GROUP BY so.id, so.order_no, c.customer_name, w.warehouse_name, so.order_date,
         so.status, so.out_status
ORDER BY so.order_date DESC;
```

## 8. 统计客户销售金额排行

适用问法：本月客户销售额排行、销售额最高客户。

```sql
SELECT
    c.customer_name,
    COUNT(DISTINCT so.id) AS order_count,
    SUM(so.total_amount) AS total_sales_amount
FROM sales_order so
JOIN customer c ON c.id = so.customer_id
WHERE so.is_deleted = 0
  AND so.status <> 'CANCELLED'
  AND so.order_date >= :start_time
  AND so.order_date < :end_time
GROUP BY c.id, c.customer_name
ORDER BY total_sales_amount DESC
LIMIT 10;
```

## 9. 查询某商品采购数量排行

适用问法：本月采购最多的商品、采购商品排行。

```sql
SELECT
    poi.product_name,
    poi.sku_code,
    poi.unit,
    SUM(poi.quantity) AS purchase_qty,
    SUM(poi.subtotal) AS purchase_amount
FROM purchase_order po
JOIN purchase_order_item poi ON poi.order_id = po.id
WHERE po.is_deleted = 0
  AND poi.is_deleted = 0
  AND po.status <> 'CANCELLED'
  AND po.order_date >= :start_time
  AND po.order_date < :end_time
GROUP BY poi.product_id, poi.product_name, poi.sku_code, poi.unit
ORDER BY purchase_qty DESC
LIMIT 10;
```

## 10. 查询某商品销售数量排行

适用问法：本月卖得最多的商品、销售商品排行。

```sql
SELECT
    soi.product_name,
    soi.sku_code,
    soi.unit,
    SUM(soi.quantity) AS sales_qty,
    SUM(soi.subtotal) AS sales_amount
FROM sales_order so
JOIN sales_order_item soi ON soi.order_id = so.id
WHERE so.is_deleted = 0
  AND soi.is_deleted = 0
  AND so.status <> 'CANCELLED'
  AND so.order_date >= :start_time
  AND so.order_date < :end_time
GROUP BY soi.product_id, soi.product_name, soi.sku_code, soi.unit
ORDER BY sales_qty DESC
LIMIT 10;
```
