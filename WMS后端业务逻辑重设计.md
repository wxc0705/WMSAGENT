# WMS 后端业务逻辑重设计

## 1. 核心原则

本次后端逻辑按 `wms_optimized_schema.sql` 的单据、库存、流水结构重构，核心目标是形成闭环：

```text
业务单据 -> 审批/确认 -> 库存增减 -> 库存流水 -> 来源单据状态回写
```

所有会改变库存的动作必须在事务中完成，不能只修改 `inventory.stock_num`。库存变化同时写入 `inventory_flow`，用
`biz_type + biz_id + biz_item_id` 追溯来源。

## 2. 库存模型

实时库存表 `inventory` 按以下维度唯一定位：

```text
product_id + warehouse_id + location_id
```

后端库存变更规则：

- 入库：按库位查库存，存在则增加 `stock_num`，不存在则创建库存行。
- 出库：按库位查库存，校验 `stock_num - locked_num >= 出库数量`，再扣减。
- 调拨：先从来源库位扣减，再向目标库位增加。
- 盘点：以盘点明细的 `diff_num` 调整库存，正数盘盈，负数盘亏。

## 3. 库存流水

已接入的 `biz_type`：

- `PURCHASE_IN`：采购入库确认
- `SALE_OUT`：销售出库确认
- `TRANSFER_OUT`：调拨调出
- `TRANSFER_IN`：调拨调入
- `TAKE_PROFIT`：盘盈
- `TAKE_LOSS`：盘亏
- `OTHER_IN`：其他入库
- `OTHER_OUT`：其他出库

流水记录字段包括变更前库存、变更后库存、操作人、仓库、库位、商品和业务来源。

## 4. 采购闭环

采购单状态：

```text
PENDING -> APPROVED / REJECTED
APPROVED -> FINISHED
```

采购入库状态：

```text
NOT_IN -> PART_IN -> ALL_IN
```

主要接口：

- `POST /api/purchase/add`：创建采购单，自动生成 `POyyyyMMddHHmmss`，写入商品快照。
- `POST /api/purchase/audit/{id}`：审批采购单，只允许 `APPROVED` 或 `REJECTED`。
- `POST /api/stockIn/create`：创建入库单，`source_type=PURCHASE` 时必须关联采购单和采购明细。
- `POST /api/stockIn/confirm/{id}`：确认入库，增加库存，写 `PURCHASE_IN` 流水，回写 `purchase_order_item.received_qty` 和
  `purchase_order.in_status`。

采购入库校验：

- 采购单必须是 `APPROVED`。
- 采购单不能已经 `ALL_IN`。
- 入库明细必须关联 `source_item_id`。
- 入库商品必须和采购明细商品一致。
- 累计入库数量不能超过采购数量。

## 5. 销售出库闭环

销售出库状态：

```text
NOT_OUT -> PART_OUT -> ALL_OUT
```

主要接口：

- `POST /api/stockOut/create`：创建出库单，`source_type=SALES` 时必须关联销售单和销售明细。
- `POST /api/stockOut/confirm/{id}`：确认出库，扣减库存，写 `SALE_OUT` 流水，回写 `sales_order_item.shipped_qty` 和
  `sales_order.out_status`。

销售出库校验：

- 销售单必须是 `APPROVED`。
- 销售单不能已经 `ALL_OUT`。
- 出库明细必须关联 `source_item_id`。
- 出库商品必须和销售明细商品一致。
- 累计出库数量不能超过销售数量。
- 可用库存必须充足。

## 6. 调拨闭环

调拨状态：

```text
PENDING / APPROVED -> DONE
```

主要接口：

- `POST /api/inventory/transfer/add`：创建调拨单，自动生成 `TRyyyyMMddHHmmss`，写商品快照。
- `POST /api/inventory/transfer/finish/{id}`：执行调拨，先扣来源库存，再加目标库存，同时写 `TRANSFER_OUT` 和 `TRANSFER_IN`
  两条流水。

调拨校验：

- 商品、来源仓库、目标仓库必须存在。
- 来源库位必须属于来源仓库，目标库位必须属于目标仓库。
- 调出位置和调入位置不能相同。
- 来源可用库存必须充足。

## 7. 盘点闭环

盘点状态：

```text
NEW -> CONFIRMED
```

主要接口：

- `POST /api/stockTake/create`：按仓库当前库存生成盘点明细，包含库位维度。
- `POST /api/stockTake/updateItem`：录入实盘数，自动计算 `diff_num = real_stock - system_stock`。
- `POST /api/stockTake/finish/{id}`：确认盘点，按差异调整库存，写 `TAKE_PROFIT` 或 `TAKE_LOSS` 流水。

盘点校验：

- 只有 `NEW` 状态可以录入和确认。
- 实盘数不能小于 0。
- 调整后库存不能小于 0。

## 8. 前端请求重点

采购入库示例：

```json
{
  "sourceType": "PURCHASE",
  "sourceId": 1,
  "items": [
    {
      "sourceItemId": 1,
      "productId": 1,
      "quantity": 20,
      "locationId": 1
    }
  ]
}
```

销售出库示例：

```json
{
  "sourceType": "SALES",
  "sourceId": 1,
  "items": [
    {
      "sourceItemId": 1,
      "productId": 1,
      "quantity": 5,
      "locationId": 1
    }
  ]
}
```

调拨执行示例：

```json
{
  "transfer": {
    "remark": "一号仓调拨到二号仓"
  },
  "items": [
    {
      "productId": 1,
      "quantity": 10,
      "fromWarehouseId": 1,
      "fromLocationId": 1,
      "toWarehouseId": 2,
      "toLocationId": 3
    }
  ]
}
```
