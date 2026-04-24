/*
  storemanagement_current_schema_upgrade.sql
  适用对象：用户当前提供的 storemanagement 实际表结构
  目标：
  1. 补齐当前 WMS 业务扩展字段，但不破坏现有后端 CRUD
  2. 增加必要索引和唯一约束，避免重复申请入/出库、同库位多商品
  3. 保留 sys_* 老权限表，不参与当前业务

  执行前建议：
  1. 先备份数据库
  2. 确认当前 inventory / stock_in / stock_out 没有脏数据
*/

SET NAMES utf8mb4;
SET
FOREIGN_KEY_CHECKS = 0;

/* =========================
   一、基础资料扩展字段
   ========================= */

ALTER TABLE `user`
    ADD COLUMN `phone` varchar(20) NULL DEFAULT NULL COMMENT '手机号' AFTER `real_name`,
  ADD COLUMN `email` varchar(100) NULL DEFAULT NULL COMMENT '邮箱' AFTER `phone`,
  ADD COLUMN `avatar` varchar(255) NULL DEFAULT NULL COMMENT '头像地址' AFTER `email`,
  ADD COLUMN `remark` varchar(255) NULL DEFAULT NULL COMMENT '备注' AFTER `status`,
  ADD COLUMN `last_login_time` datetime NULL DEFAULT NULL COMMENT '最后登录时间' AFTER `remark`,
  ADD COLUMN `last_login_ip` varchar(50) NULL DEFAULT NULL COMMENT '最后登录IP' AFTER `last_login_time`;

ALTER TABLE `supplier`
    ADD COLUMN `supplier_type` varchar(20) NULL DEFAULT NULL COMMENT '供应商类型' AFTER `supplier_name`,
  ADD COLUMN `supplier_level` varchar(20) NULL DEFAULT NULL COMMENT '供应商等级' AFTER `supplier_type`,
  ADD COLUMN `settlement_method` varchar(30) NULL DEFAULT NULL COMMENT '结算方式' AFTER `supplier_level`,
  ADD COLUMN `email` varchar(100) NULL DEFAULT NULL COMMENT '邮箱' AFTER `contact_phone`,
  ADD COLUMN `tax_no` varchar(50) NULL DEFAULT NULL COMMENT '税号' AFTER `email`,
  ADD COLUMN `bank_name` varchar(100) NULL DEFAULT NULL COMMENT '开户行' AFTER `tax_no`,
  ADD COLUMN `bank_account` varchar(100) NULL DEFAULT NULL COMMENT '银行账号' AFTER `bank_name`,
  ADD COLUMN `last_supply_time` datetime NULL DEFAULT NULL COMMENT '最近供货时间' AFTER `status`,
  ADD COLUMN `remark` varchar(255) NULL DEFAULT NULL COMMENT '备注' AFTER `last_supply_time`;

ALTER TABLE `customer`
    ADD COLUMN `customer_level` varchar(20) NULL DEFAULT NULL COMMENT '客户等级' AFTER `customer_name`,
  ADD COLUMN `industry_type` varchar(50) NULL DEFAULT NULL COMMENT '行业类型' AFTER `customer_level`,
  ADD COLUMN `email` varchar(100) NULL DEFAULT NULL COMMENT '邮箱' AFTER `contact_phone`,
  ADD COLUMN `credit_limit` decimal(12,2) NOT NULL DEFAULT 0.00 COMMENT '信用额度' AFTER `email`,
  ADD COLUMN `last_order_time` datetime NULL DEFAULT NULL COMMENT '最近下单时间' AFTER `status`,
  ADD COLUMN `remark` varchar(255) NULL DEFAULT NULL COMMENT '备注' AFTER `last_order_time`;

ALTER TABLE `warehouse`
    ADD COLUMN `warehouse_type` varchar(20) NULL DEFAULT NULL COMMENT '仓库类型' AFTER `warehouse_name`,
  ADD COLUMN `contact_person` varchar(50) NULL DEFAULT NULL COMMENT '负责人' AFTER `address`,
  ADD COLUMN `contact_phone` varchar(20) NULL DEFAULT NULL COMMENT '联系电话' AFTER `contact_person`,
  ADD COLUMN `area_size` decimal(10,2) NULL DEFAULT NULL COMMENT '面积(㎡)' AFTER `contact_phone`,
  ADD COLUMN `capacity` int NULL DEFAULT NULL COMMENT '容量' AFTER `area_size`,
  ADD COLUMN `sort_no` int NOT NULL DEFAULT 0 COMMENT '排序号' AFTER `capacity`,
  ADD COLUMN `remark` varchar(255) NULL DEFAULT NULL COMMENT '备注' AFTER `sort_no`;

ALTER TABLE `location`
    ADD COLUMN `location_type` varchar(20) NULL DEFAULT NULL COMMENT '库位类型' AFTER `location_name`,
  ADD COLUMN `area_code` varchar(20) NULL DEFAULT NULL COMMENT '区域编码' AFTER `location_type`,
  ADD COLUMN `aisle_code` varchar(20) NULL DEFAULT NULL COMMENT '巷道编码' AFTER `area_code`,
  ADD COLUMN `shelf_code` varchar(20) NULL DEFAULT NULL COMMENT '货架编码' AFTER `aisle_code`,
  ADD COLUMN `bin_code` varchar(20) NULL DEFAULT NULL COMMENT '货格编码' AFTER `shelf_code`,
  ADD COLUMN `allow_mixed_product` tinyint NOT NULL DEFAULT 0 COMMENT '是否允许混放 1是0否' AFTER `bin_code`,
  ADD COLUMN `sort_no` int NOT NULL DEFAULT 0 COMMENT '排序号' AFTER `allow_mixed_product`,
  ADD COLUMN `remark` varchar(255) NULL DEFAULT NULL COMMENT '备注' AFTER `sort_no`;

ALTER TABLE `product`
    ADD COLUMN `barcode` varchar(50) NULL DEFAULT NULL COMMENT '条码' AFTER `sku_code`,
  ADD COLUMN `category_name` varchar(50) NULL DEFAULT NULL COMMENT '分类名称' AFTER `product_name`,
  ADD COLUMN `brand_name` varchar(50) NULL DEFAULT NULL COMMENT '品牌名称' AFTER `category_name`;

/* =========================
   二、单据状态扩展字段
   ========================= */

ALTER TABLE `purchase_order`
    ADD COLUMN `apply_in_status` varchar(20) NOT NULL DEFAULT 'NOT_APPLY' COMMENT 'NOT_APPLY/APPLIED' AFTER `in_status`,
  ADD COLUMN `apply_in_time` datetime NULL DEFAULT NULL COMMENT '申请入库时间' AFTER `apply_in_status`,
  ADD COLUMN `apply_in_user` bigint NULL DEFAULT NULL COMMENT '申请入库人' AFTER `apply_in_time`;

ALTER TABLE `sales_order`
    ADD COLUMN `apply_out_status` varchar(20) NOT NULL DEFAULT 'NOT_APPLY' COMMENT 'NOT_APPLY/APPLIED' AFTER `out_status`,
  ADD COLUMN `apply_out_time` datetime NULL DEFAULT NULL COMMENT '申请出库时间' AFTER `apply_out_status`,
  ADD COLUMN `apply_out_user` bigint NULL DEFAULT NULL COMMENT '申请出库人' AFTER `apply_out_time`;

ALTER TABLE `purchase_order`
    ADD CONSTRAINT `purchase_order_ibfk_6`
        FOREIGN KEY (`apply_in_user`) REFERENCES `user` (`id`) ON DELETE SET NULL ON UPDATE RESTRICT;

ALTER TABLE `sales_order`
    ADD CONSTRAINT `sales_order_ibfk_6`
        FOREIGN KEY (`apply_out_user`) REFERENCES `user` (`id`) ON DELETE SET NULL ON UPDATE RESTRICT;

/* =========================
   三、出入库、调拨、流水补充字段
   ========================= */

ALTER TABLE `stock_in`
    ADD COLUMN `source_no` varchar(50) NULL DEFAULT NULL COMMENT '来源单号' AFTER `source_id`,
  ADD COLUMN `confirm_user` bigint NULL DEFAULT NULL COMMENT '实际确认入库人' AFTER `approve_time`,