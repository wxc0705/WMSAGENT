# storemanagement.sql 可入 RAG 的 Schema 文档模板

## 1. RAG 编写原则

1. 每张表单独成卡，不要把所有 `CREATE TABLE` 直接平铺进向量库。
2. 每张表都要写清楚四件事：
   - 这张表管什么业务
   - 这张表的主键/关键字段
   - 它和哪些表有关系
   - 它能回答哪些问题
3. 流程表和主数据表分开写。
4. 状态字段、枚举字段、计算字段要单独标注。
5. 一张卡控制在“能被检索命中、能被大模型直接理解”的长度，不要太碎。

## 2. 建议切片方式

```mermaid
flowchart TD
    A["schema 总览"] --> B["基础主数据"]
    A --> C["库存中心"]
    A --> D["采购流程"]
    A --> E["销售流程"]
    A --> F["调拨 / 盘点"]
    A --> G["Agent / RAG / 通知"]

    B --> B1["warehouse / location / product / supplier / customer / user"]
    C --> C1["inventory / inventory_flow"]
    D --> D1["purchase_order / purchase_order_item / stock_in / stock_in_item / stock_in_approval"]
    E --> E1["sales_order / sales_order_item / stock_out / stock_out_item / stock_out_approval"]
    F --> F1["inventory_transfer / inventory_transfer_item / stock_take / stock_take_item"]
    G --> G1["agent_* / rag_* / biz_notification / chat_history"]
```

## 3. 表卡模板

```md
### 表名：xxx
- 中文名：
- 所属业务域：
- 业务用途：
- 主键：
- 唯一约束：
- 关键字段：
- 状态字段：
- 关联表：
- 计算口径：
- 常见问法：
- 注意事项：
```

## 4. 全局数据分层

### 4.1 基础主数据

| 表名 | 作用 | 关键字段 |
| --- | --- | --- |
| `warehouse` | 仓库主数据 | `warehouse_code`、`warehouse_name`、`warehouse_type`、`status` |
| `location` | 库位主数据 | `warehouse_id`、`location_code`、`location_name`、`location_type`、`status` |
| `product` | 商品主数据 | `sku_code`、`barcode`、`product_name`、`spec`、`unit`、`sale_price`、`purchase_price`、`safe_stock`、`status` |
| `supplier` | 供应商主数据 | `supplier_code`、`supplier_name`、`supplier_level`、`settlement_method`、`status` |
| `customer` | 客户主数据 | `customer_code`、`customer_name`、`customer_level`、`industry_type`、`credit_limit`、`status` |
| `user` | 业务账号 | `username`、`real_name`、`role`、`status` |
| `sys_user` | 系统账号 | `username`、`password`、`status` |
| `sys_role` | 系统角色 | `role_name` |
| `sys_permission` | 权限点 | `perm_code` |
| `sys_role_perm` | 角色权限关联 | `role_id`、`perm_id` |
| `sys_user_role` | 用户角色关联 | `user_id`、`role_id` |
| `system_setting` | 系统配置 | `setting_key`、`setting_value`、`description` |

### 4.2 库存中心

| 表名 | 作用 | 关键字段 |
| --- | --- | --- |
| `inventory` | 当前库存快照 | `product_id`、`warehouse_id`、`location_id`、`stock_num`、`locked_num`、`available_num` |
| `inventory_flow` | 库存流水账 | `biz_type`、`biz_id`、`source_no`、`biz_item_id`、`change_num`、`before_stock`、`after_stock` |

### 4.3 采购中心

| 表名 | 作用 | 关键字段 |
| --- | --- | --- |
| `purchase_order` | 采购单主表 | `order_no`、`supplier_id`、`warehouse_id`、`order_date`、`expected_arrival_date`、`total_amount`、`status`、`in_status`、`apply_in_status` |
| `purchase_order_item` | 采购单明细 | `order_id`、`product_id`、`quantity`、`unit_price`、`subtotal`、`received_qty` |
| `stock_in` | 入库单主表 | `in_no`、`source_type`、`source_id`、`source_no`、`warehouse_id`、`supplier_id`、`total_num`、`status` |
| `stock_in_item` | 入库单明细 | `stock_in_id`、`source_item_id`、`product_id`、`sku_code`、`quantity`、`location_id` |
| `stock_in_approval` | 入库审批记录 | `stock_in_id`、`approver_id`、`approval_status`、`approval_time` |

### 4.4 销售中心

| 表名 | 作用 | 关键字段 |
| --- | --- | --- |
| `sales_order` | 销售单主表 | `order_no`、`customer_id`、`warehouse_id`、`order_date`、`total_amount`、`status`、`out_status`、`apply_out_status` |
| `sales_order_item` | 销售单明细 | `order_id`、`product_id`、`quantity`、`unit_price`、`subtotal`、`shipped_qty` |
| `stock_out` | 出库单主表 | `out_no`、`source_type`、`source_id`、`source_no`、`warehouse_id`、`customer_id`、`total_num`、`status` |
| `stock_out_item` | 出库单明细 | `stock_out_id`、`source_item_id`、`product_id`、`sku_code`、`quantity`、`location_id` |
| `stock_out_approval` | 出库审批记录 | `stock_out_id`、`approver_id`、`approval_status`、`approval_time` |

### 4.5 调拨与盘点

| 表名 | 作用 | 关键字段 |
| --- | --- | --- |
| `inventory_transfer` | 调拨单主表 | `transfer_no`、`transfer_date`、`status`、`total_num`、`create_user`、`approve_user` |
| `inventory_transfer_item` | 调拨单明细 | `transfer_id`、`product_id`、`quantity`、`from_warehouse_id`、`from_location_id`、`to_warehouse_id`、`to_location_id` |
| `stock_take` | 盘点单主表 | `take_no`、`warehouse_id`、`status` |
| `stock_take_item` | 盘点单明细 | `stock_take_id`、`product_id`、`location_id`、`system_stock`、`real_stock`、`diff_num` |

### 4.6 Agent / RAG / 通知

| 表名 | 作用 | 关键字段 |
| --- | --- | --- |
| `agent_conversation` | 会话主表 | `user_id`、`title`、`summary` |
| `agent_message` | 会话消息 | `conversation_id`、`user_id`、`role`、`message_type`、`content` |
| `agent_entity_memory` | 实体记忆 | `conversation_id`、`entity_type`、`entity_key`、`entity_name`、`metadata_json` |
| `agent_trace` | 整次请求轨迹 | `original_question`、`corrected_question`、`route`、`intent`、`answer`、`success` |
| `agent_trace_step` | 分步执行轨迹 | `trace_id`、`step_no`、`step_type`、`action_type`、`sql_text`、`data_json`、`row_count` |
| `rag_document` | RAG 文档主表 | `file_name`、`file_type`、`sha256`、`status`、`parent_chunk_count`、`child_chunk_count` |
| `rag_parent_chunk` | 父切片 | `document_id`、`chunk_no`、`title`、`content`、`token_estimate` |
| `biz_notification` | 业务通知 | `message_key`、`biz_type`、`biz_id`、`biz_no`、`title`、`content`、`level`、`target_role`、`target_user_id`、`is_read` |
| `chat_history` | 旧聊天记录 | `user_id`、`role`、`content` |

## 5. 重点流程卡

### 5.1 库存逻辑

- `inventory` 是当前库存快照。
- `stock_num` 表示总库存，`locked_num` 表示锁定库存。
- `available_num` 通常按 `stock_num - locked_num` 计算。
- `inventory_flow` 记录每一次库存变化，适合做审计和追溯。
- 典型问题：
  - 某仓库某商品当前有多少库存
  - 哪些单据导致库存变化
  - 某段时间库存变化趋势

### 5.2 采购流程

- 采购主链路由 `purchase_order` + `purchase_order_item` 表达。
- 采购到货后进入 `stock_in` + `stock_in_item`。
- 审批过程由 `stock_in_approval` 记录。
- 入库完成后更新 `inventory`，同时写入 `inventory_flow`。
- 典型问题：
  - 某供应商最近采购了什么
  - 某采购单到货了多少
  - 某商品还有多少未入库数量

### 5.3 销售流程

- 销售主链路由 `sales_order` + `sales_order_item` 表达。
- 发货执行落到 `stock_out` + `stock_out_item`。
- 审批过程由 `stock_out_approval` 记录。
- 出库完成后更新 `inventory`，同时写入 `inventory_flow`。
- 典型问题：
  - 某客户下了哪些订单
  - 某销售单出库了多少
  - 某商品是否存在缺货风险

### 5.4 调拨流程

- `inventory_transfer` 用于跨仓或跨库位调拨。
- 明细在 `inventory_transfer_item`。
- 调拨前后需要分别确认源仓和目标仓位置。
- 调拨完成后通常会同步更新库存快照和流水。
- 典型问题：
  - 某仓库是否有可调拨库存
  - 某调拨单是否完成
  - 哪些商品从哪个库位调到了哪个库位

### 5.5 盘点流程

- `stock_take` 是盘点主表。
- `stock_take_item` 记录系统库存、实盘库存和差异。
- `system_stock` 与 `real_stock` 的差额写入 `diff_num`。
- 盘点结果通常用于修正库存和补充流水。
- 典型问题：
  - 某仓库盘点差异有多大
  - 哪些商品盘盈或盘亏

### 5.6 通知与追踪

- `biz_notification` 用来承载业务通知和前端待办。
- `message_key` 适合做幂等键。
- `agent_trace` 记录一次问答或分析请求的总过程。
- `agent_trace_step` 记录每一步执行细节，适合排查 NL2SQL 和工具调用问题。

## 6. 状态字段建议写法

> 下面是 RAG 文档中建议保留的状态描述方式。具体取值以项目代码为准。

- `purchase_order.status`：采购单状态
- `purchase_order.in_status`：入库进度，通常描述为未入库、部分入库、全部入库
- `purchase_order.apply_in_status`：是否已发起入库申请
- `sales_order.status`：销售单状态
- `sales_order.out_status`：出库进度，通常描述为未出库、部分出库、全部出库
- `sales_order.apply_out_status`：是否已发起出库申请
- `stock_in.status`：入库单状态
- `stock_out.status`：出库单状态
- `inventory_transfer.status`：调拨单状态
- `stock_take.status`：盘点单状态
- `biz_notification.is_read`：是否已读

## 7. NL2SQL 入库建议

1. 先把表卡写成自然语言，再入向量库。
2. 每张表的字段说明里最好带中文别名。
3. 对“主表 + 明细表 + 状态字段 + 关联表”一起写，效果比只放 DDL 好很多。
4. 计算字段要明确写公式，例如：
   - `available_num = stock_num - locked_num`
5. 查询意图要按业务话术写：
   - “最近入库的采购单”
   - “某客户未发货订单”
   - “仓库缺货商品”
   - “盘点差异明细”

## 8. 可直接复制的补充模板

```md
### 表名：purchase_order
- 中文名：采购单主表
- 所属业务域：采购中心
- 业务用途：记录供应商采购订单、审核状态、入库进度与申请信息
- 主键：id
- 关键字段：order_no、supplier_id、warehouse_id、order_date、expected_arrival_date、total_amount
- 状态字段：status、in_status、apply_in_status
- 关联表：purchase_order_item、stock_in、stock_in_item
- 计算口径：按订单明细汇总 total_amount；入库进度由 received_qty / quantity 计算
- 常见问法：这个采购单到货了吗？还有多少未入库？某供应商最近下了哪些采购单？
- 注意事项：查询时要区分订单状态和入库进度状态
```

```md
### 表名：inventory
- 中文名：当前库存快照
- 所属业务域：库存中心
- 业务用途：记录商品在仓库和库位上的实时库存、锁定库存和可用库存
- 主键：id
- 关键字段：product_id、warehouse_id、location_id、stock_num、locked_num、available_num
- 状态字段：无独立状态字段
- 关联表：product、warehouse、location、inventory_flow
- 计算口径：available_num = stock_num - locked_num
- 常见问法：某仓某库位还有多少可用库存？哪些商品库存低于安全线？
- 注意事项：这是当前库存快照，不是历史流水
```
