---
docCategory: 数据库说明
businessModule: wms_overview
relatedTables:
  - warehouse
  - location
  - product
  - inventory
  - inventory_flow
  - purchase_order
  - purchase_order_item
  - sales_order
  - sales_order_item
  - stock_in
  - stock_in_item
  - stock_out
  - stock_out_item
  - inventory_transfer
  - inventory_transfer_item
  - stock_take
  - stock_take_item
  - supplier
  - customer
  - user
keywords:
  - WMS
  - 仓库管理
  - 数据库结构
  - 表关系
  - 业务查询
  - SQL生成
---

# WMS 数据库总览

本文档用于帮助业务 SQL 生成流程理解 WMS 数据库的业务分层、核心表关系、通用字段含义、状态枚举和查询约束。

## 1. 系统业务分层

| 业务域 | 核心表 | 主要用途 |
| --- | --- | --- |
| 基础资料 | `product`, `warehouse`, `location`, `supplier`, `customer`, `user` | 商品、仓库、库位、供应商、客户、业务用户等主数据 |
| 实时库存 | `inventory` | 当前商品在仓库、库位维度的库存快照 |
| 库存流水 | `inventory_flow` | 每次入库、出库、调拨、盘点造成的库存变动记录 |
| 采购 | `purchase_order`, `purchase_order_item` | 采购申请、审批、采购明细、采购入库进度 |
| 销售 | `sales_order`, `sales_order_item` | 销售订单、销售明细、销售出库进度 |
| 入库 | `stock_in`, `stock_in_item`, `stock_in_approval` | 入库单、入库明细、入库审批 |
| 出库 | `stock_out`, `stock_out_item`, `stock_out_approval` | 出库单、出库明细、出库审批 |
| 调拨 | `inventory_transfer`, `inventory_transfer_item` | 仓库或库位之间的库存转移 |
| 盘点 | `stock_take`, `stock_take_item` | 库存盘点和账实差异 |
| 通知 | `biz_notification` | 业务消息提醒 |
| Agent 运行日志 | `agent_conversation`, `agent_message`, `agent_trace`, `agent_trace_step`, `agent_entity_memory` | 问答会话、追踪、实体记忆 |
| RAG 文档 | `rag_document`, `rag_parent_chunk` | 文档入库、父 chunk 信息 |

## 2. 核心实体识别范围

业务 SQL 生成不应只识别仓库、商品、时间、状态、单据类型。WMS 问题中的常见实体包括：

| 实体类型 | 常见表达 | 对应表/字段 |
| --- | --- | --- |
| 商品 | 商品、SKU、条码、规格、品牌、分类 | `product.product_name`, `product.sku_code`, `product.barcode`, `product.spec`, `product.brand_name`, `product.category_name` |
| 仓库 | 仓库、仓、库房 | `warehouse.warehouse_name`, `warehouse.warehouse_code`, `warehouse.warehouse_type` |
| 库位 | 库位、货架、区域、巷道、货格 | `location.location_code`, `location.location_name`, `location.area_code`, `location.aisle_code`, `location.shelf_code`, `location.bin_code` |
| 供应商 | 供应商、供货方、厂家 | `supplier.supplier_name`, `supplier.supplier_code` |
| 客户 | 客户、收货方、购买方 | `customer.customer_name`, `customer.customer_code` |
| 用户 | 创建人、审批人、确认人、操作人、业务员 | `user.username`, `user.real_name`, `user.role` |
| 单据号 | 采购单号、销售单号、入库单号、出库单号、调拨单号、盘点单号、来源单号 | `order_no`, `in_no`, `out_no`, `transfer_no`, `take_no`, `source_no` |
| 单据类型 | 采购、销售、入库、出库、调拨、盘点 | 由目标表和 `source_type`, `biz_type` 共同确定 |
| 状态 | 待审批、已审批、已完成、已取消、未入库、部分入库、全部入库、未出库、部分出库、全部出库 | 各业务表 `status`, `in_status`, `out_status`, `apply_*_status`, `approval_status` |
| 时间 | 今天、昨天、本周、本月、最近 7 天、申请时间、审批时间、确认时间、创建时间 | `order_date`, `create_time`, `update_time`, `approve_time`, `confirm_time`, `audit_time` |
| 数量金额 | 库存、可用库存、锁定库存、采购数量、销售数量、出入库数量、金额 | `stock_num`, `locked_num`, `available_num`, `quantity`, `total_num`, `total_amount`, `subtotal` |
| 审批 | 采购审批、销售审批、入库审批、出库审批、调拨审批 | `audit_user`, `audit_time`, `approve_user`, `approve_time`, approval tables |
| 删除标记 | 是否逻辑删除 | `purchase_order.is_deleted`, `purchase_order_item.is_deleted`, `sales_order.is_deleted`, `sales_order_item.is_deleted` |

## 3. 主业务关系图

```mermaid
flowchart TD
    P["product 商品"] --> I["inventory 实时库存"]
    W["warehouse 仓库"] --> I
    L["location 库位"] --> I
    W --> L

    S["supplier 供应商"] --> PO["purchase_order 采购订单"]
    PO --> POI["purchase_order_item 采购明细"]
    P --> POI
    PO --> SI["stock_in 入库单"]
    SI --> SII["stock_in_item 入库明细"]
    P --> SII
    L --> SII

    C["customer 客户"] --> SO["sales_order 销售订单"]
    SO --> SOI["sales_order_item 销售明细"]
    P --> SOI
    SO --> STO["stock_out 出库单"]
    STO --> STOI["stock_out_item 出库明细"]
    P --> STOI
    L --> STOI

    IT["inventory_transfer 调拨单"] --> ITI["inventory_transfer_item 调拨明细"]
    P --> ITI
    W --> ITI
    L --> ITI

    ST["stock_take 盘点单"] --> STI["stock_take_item 盘点明细"]
    P --> STI
    L --> STI

    SI --> IF["inventory_flow 库存流水"]
    STO --> IF
    IT --> IF
    ST --> IF
```

## 4. 通用查询规则

1. 查询当前库存优先使用 `inventory`，不要用 `inventory_flow` 倒推当前库存。
2. 查询库存变动历史、入库出库轨迹、操作人、来源单号时使用 `inventory_flow`。
3. 查询采购订单主信息使用 `purchase_order`；查询采购商品明细使用 `purchase_order_item`。
4. 查询销售订单主信息使用 `sales_order`；查询销售商品明细使用 `sales_order_item`。
5. 查询真实入库单使用 `stock_in` 和 `stock_in_item`；查询真实出库单使用 `stock_out` 和 `stock_out_item`。
6. 查询调拨使用 `inventory_transfer` 和 `inventory_transfer_item`，不要把调拨直接等同于普通出入库。
7. 查询盘点差异使用 `stock_take` 和 `stock_take_item`。
8. 订单和订单明细表有 `is_deleted` 字段，业务查询默认追加 `is_deleted = 0`。
9. 主数据表有 `status` 字段，查询有效商品、仓库、库位、客户、供应商、用户时默认追加 `status = 1`。
10. SQL 生成应默认只生成 `SELECT` 查询，不生成 `INSERT`, `UPDATE`, `DELETE`, `DROP`, `ALTER` 等写操作。

## 5. 常用状态枚举

### 5.1 采购订单 `purchase_order`

| 字段 | 枚举 | 中文含义 |
| --- | --- | --- |
| `status` | `PENDING` | 待审批 |
| `status` | `APPROVED` | 已审批 |
| `status` | `REJECTED` | 已驳回 |
| `status` | `CANCELLED` | 已取消 |
| `status` | `FINISHED` | 已完成 |
| `in_status` | `NOT_IN` | 未入库 |
| `in_status` | `PART_IN` | 部分入库 |
| `in_status` | `ALL_IN` | 全部入库 |
| `apply_in_status` | `NOT_APPLY` | 未申请入库 |
| `apply_in_status` | `APPLIED` | 已申请入库 |

### 5.2 销售订单 `sales_order`

| 字段 | 枚举 | 中文含义 |
| --- | --- | --- |
| `status` | `PENDING` | 待审批 |
| `status` | `APPROVED` | 已审批 |
| `status` | `REJECTED` | 已驳回 |
| `status` | `CANCELLED` | 已取消 |
| `status` | `FINISHED` | 已完成 |
| `out_status` | `NOT_OUT` | 未出库 |
| `out_status` | `PART_OUT` | 部分出库 |
| `out_status` | `ALL_OUT` | 全部出库 |
| `apply_out_status` | `NOT_APPLY` | 未申请出库 |
| `apply_out_status` | `APPLIED` | 已申请出库 |

### 5.3 入库/出库单

| 表 | 字段 | 枚举 | 中文含义 |
| --- | --- | --- | --- |
| `stock_in`, `stock_out` | `status` | `NEW` | 新建 |
| `stock_in`, `stock_out` | `status` | `PENDING` | 待审批 |
| `stock_in`, `stock_out` | `status` | `APPROVED` | 已审批 |
| `stock_in`, `stock_out` | `status` | `REJECTED` | 已驳回 |
| `stock_in`, `stock_out` | `status` | `DONE` | 已完成 |
| `stock_in_approval`, `stock_out_approval` | `approval_status` | `PENDING` | 待审批 |
| `stock_in_approval`, `stock_out_approval` | `approval_status` | `APPROVED` | 已通过 |
| `stock_in_approval`, `stock_out_approval` | `approval_status` | `REJECTED` | 已驳回 |

### 5.4 调拨/盘点

| 表 | 字段 | 枚举 | 中文含义 |
| --- | --- | --- | --- |
| `inventory_transfer` | `status` | `PENDING` | 待审批 |
| `inventory_transfer` | `status` | `APPROVED` | 已审批 |
| `inventory_transfer` | `status` | `DONE` | 已完成 |
| `inventory_transfer` | `status` | `CANCELLED` | 已取消 |
| `stock_take` | `status` | `NEW` | 新建 |
| `stock_take` | `status` | `CONFIRMED` | 已确认 |
| `stock_take` | `status` | `CANCELLED` | 已取消 |

## 6. 库存口径

| 指标 | 推荐字段/公式 | 说明 |
| --- | --- | --- |
| 现有库存 | `inventory.stock_num` | 当前账面库存 |
| 锁定库存 | `inventory.locked_num` | 已被业务占用但未完成出库的库存 |
| 可用库存 | `inventory.available_num` 或 `inventory.stock_num - inventory.locked_num` | `available_num` 是生成列，等于现有库存减锁定库存 |
| 入库数量 | `stock_in_item.quantity` 或 `inventory_flow.change_num > 0` | 入库单明细或正向库存流水 |
| 出库数量 | `stock_out_item.quantity` 或 `inventory_flow.change_num < 0` 的绝对值 | 出库单明细或负向库存流水 |
| 调拨数量 | `inventory_transfer_item.quantity` | 调拨明细数量 |
| 盘点差异 | `stock_take_item.diff_num` | 实际库存减系统库存 |

## 7. 常见问法到表的映射

| 用户问题 | 优先表 | 补充关联 |
| --- | --- | --- |
| 某商品现在还有多少库存 | `inventory` | `product`, `warehouse`, `location` |
| 某仓库库存排行 | `inventory` | `product`, `warehouse` |
| 哪些商品低于安全库存 | `inventory`, `product` | 可按仓库、库位分组 |
| 某商品最近的库存变动 | `inventory_flow` | `product`, `warehouse`, `location`, `user` |
| 某采购单采购了哪些商品 | `purchase_order`, `purchase_order_item` | `supplier`, `warehouse`, `product` |
| 待入库采购单有哪些 | `purchase_order` | `supplier`, `warehouse` |
| 某销售单出库进度 | `sales_order`, `sales_order_item` | `customer`, `warehouse`, `product` |
| 待出库销售单有哪些 | `sales_order` | `customer`, `warehouse` |
| 某入库单明细 | `stock_in`, `stock_in_item` | `supplier`, `warehouse`, `product`, `location` |
| 某出库单明细 | `stock_out`, `stock_out_item` | `customer`, `warehouse`, `product`, `location` |
| 某调拨单从哪到哪 | `inventory_transfer`, `inventory_transfer_item` | `warehouse`, `location`, `product`, `user` |
| 盘点差异商品有哪些 | `stock_take`, `stock_take_item` | `warehouse`, `location`, `product` |
| 未读业务通知 | `biz_notification` | `user` |
| Agent 为什么生成某条 SQL | `agent_trace`, `agent_trace_step` | `agent_conversation`, `user` |

## 8. SQL 生成注意事项

1. 汇总数量必须使用 `SUM`，不要把明细行数量或记录数误认为总数量。
2. 排行类问题应包含 `ORDER BY` 和合理 `LIMIT`。
3. 明细类问题应包含单据号、名称、状态、时间、数量等可读字段。
4. 关联用户时优先展示 `user.real_name`，没有真实姓名时可展示 `username`。
5. 关联商品时优先展示 `product.product_name`, `product.sku_code`, `product.spec`, `product.unit`。
6. 关联仓库时展示 `warehouse.warehouse_name` 和必要的 `warehouse_code`。
7. 关联库位时展示 `location.location_code`, `location.location_name`。
8. 查询时间范围时使用半开区间：`>= 开始时间 AND < 结束时间`，避免日期边界遗漏。
9. 用户只问“最近”但未说明天数时，可默认最近 7 天；只问“本月”时使用当前月第一天到下月第一天。
10. 结果转自然语言时，要说明统计口径，例如“当前库存来自 inventory 实时库存表”“出库数量来自 stock_out_item 明细表”。
