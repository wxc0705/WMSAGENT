/*
  WMS current schema business optimization.
  Base: the storemanagement schema exported on 2026-04-24 21:16:53.

  Run this before wms_seed_current_schema.sql.
  It only fills fields that are still missing from the current exported schema.
*/

SET NAMES utf8mb4;
SET
FOREIGN_KEY_CHECKS = 0;

ALTER TABLE `stock_in`
    ADD COLUMN `source_no` varchar(50) NULL DEFAULT NULL COMMENT '来源单号' AFTER `source_id`,
  ADD COLUMN `supplier` varchar(100) NULL DEFAULT NULL COMMENT '供应商名称快照/其他来源名称' AFTER `supplier_id`,
  ADD COLUMN `confirm_user` bigint NULL DEFAULT NULL COMMENT '实际确认入库人' AFTER `approve_time`,
  ADD COLUMN `confirm_time` datetime NULL DEFAULT NULL COMMENT '实际确认入库时间' AFTER `confirm_user`;

ALTER TABLE `stock_out`
    ADD COLUMN `source_no` varchar(50) NULL DEFAULT NULL COMMENT '来源单号' AFTER `source_id`,
  ADD COLUMN `customer` varchar(100) NULL DEFAULT NULL COMMENT '客户名称快照/其他去向名称' AFTER `customer_id`,
  ADD COLUMN `confirm_user` bigint NULL DEFAULT NULL COMMENT '实际确认出库人' AFTER `approve_time`,
  ADD COLUMN `confirm_time` datetime NULL DEFAULT NULL COMMENT '实际确认出库时间' AFTER `confirm_user`;

ALTER TABLE `inventory_flow`
    ADD COLUMN `source_no` varchar(50) NULL DEFAULT NULL COMMENT '来源单号' AFTER `biz_id`;

ALTER TABLE `inventory_transfer`
    ADD COLUMN `total_num` int NOT NULL DEFAULT 0 COMMENT '调拨总数' AFTER `status`;

ALTER TABLE `stock_in`
    ADD INDEX `idx_stock_in_source_no` (`source_no`),
  ADD INDEX `idx_stock_in_confirm_user` (`confirm_user`),
  ADD INDEX `idx_stock_in_confirm_time` (`confirm_time`),
  ADD UNIQUE INDEX `uk_stock_in_source` (`source_type`, `source_id`),
  ADD CONSTRAINT `stock_in_ibfk_5`
    FOREIGN KEY (`confirm_user`) REFERENCES `user` (`id`) ON
DELETE
SET NULL ON UPDATE RESTRICT;

ALTER TABLE `stock_out`
    ADD INDEX `idx_stock_out_source_no` (`source_no`),
  ADD INDEX `idx_stock_out_confirm_user` (`confirm_user`),
  ADD INDEX `idx_stock_out_confirm_time` (`confirm_time`),
  ADD UNIQUE INDEX `uk_stock_out_source` (`source_type`, `source_id`),
  ADD CONSTRAINT `stock_out_ibfk_5`
    FOREIGN KEY (`confirm_user`) REFERENCES `user` (`id`) ON
DELETE
SET NULL ON UPDATE RESTRICT;

ALTER TABLE `inventory_flow`
    ADD INDEX `idx_inventory_flow_source_no` (`source_no`),
  ADD INDEX `idx_inventory_flow_location_time` (`location_id`, `create_time`);

ALTER TABLE `inventory`
    ADD UNIQUE INDEX `uk_inventory_location_single_product` (`location_id`),
    ADD CONSTRAINT `chk_inventory_stock_num_nonnegative` CHECK (`stock_num` >= 0),
    ADD CONSTRAINT `chk_inventory_locked_num_nonnegative` CHECK (`locked_num` >= 0),
    ADD CONSTRAINT `chk_inventory_locked_lte_stock` CHECK (`locked_num` <= `stock_num`);

ALTER TABLE `purchase_order`
    ADD INDEX `idx_purchase_apply_in_status` (`apply_in_status`);

ALTER TABLE `sales_order`
    ADD INDEX `idx_sales_apply_out_status` (`apply_out_status`);

ALTER TABLE `supplier`
    ADD INDEX `idx_supplier_status_level` (`status`, `supplier_level`),
  ADD INDEX `idx_supplier_last_supply_time` (`last_supply_time`);

ALTER TABLE `customer`
    ADD INDEX `idx_customer_status_level` (`status`, `customer_level`),
  ADD INDEX `idx_customer_last_order_time` (`last_order_time`);

ALTER TABLE `warehouse`
    ADD INDEX `idx_warehouse_status_sort` (`status`, `sort_no`);

ALTER TABLE `location`
    ADD INDEX `idx_location_warehouse_status_sort` (`warehouse_id`, `status`, `sort_no`);

SET
FOREIGN_KEY_CHECKS = 1;

/*
  If this script fails on a unique constraint, check dirty data first:

  SELECT location_id, COUNT(*)
  FROM inventory
  WHERE location_id IS NOT NULL
  GROUP BY location_id
  HAVING COUNT(*) > 1;

  SELECT source_type, source_id, COUNT(*)
  FROM stock_in
  WHERE source_id IS NOT NULL
  GROUP BY source_type, source_id
  HAVING COUNT(*) > 1;

  SELECT source_type, source_id, COUNT(*)
  FROM stock_out
  WHERE source_id IS NOT NULL
  GROUP BY source_type, source_id
  HAVING COUNT(*) > 1;
*/
