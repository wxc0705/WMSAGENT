SET NAMES utf8mb4;
SET
FOREIGN_KEY_CHECKS = 0;

-- =========================
-- 1. 用户扩展字段
-- =========================
ALTER TABLE `user`
    ADD COLUMN IF NOT EXISTS `phone` varchar (20) DEFAULT NULL COMMENT '手机号' AFTER `status`,
    ADD COLUMN IF NOT EXISTS `email` varchar (100) DEFAULT NULL COMMENT '邮箱' AFTER `phone`,
    ADD COLUMN IF NOT EXISTS `avatar` varchar (255) DEFAULT NULL COMMENT '头像' AFTER `email`,
    ADD COLUMN IF NOT EXISTS `remark` varchar (255) DEFAULT NULL COMMENT '备注' AFTER `avatar`,
    ADD COLUMN IF NOT EXISTS `last_login_time` datetime DEFAULT NULL COMMENT '最后登录时间' AFTER `remark`,
    ADD COLUMN IF NOT EXISTS `last_login_ip` varchar (64) DEFAULT NULL COMMENT '最后登录IP' AFTER `last_login_time`;

-- =========================
-- 2. 仓库、库位、商品主数据
-- =========================
ALTER TABLE `warehouse`
    ADD COLUMN IF NOT EXISTS `warehouse_type` varchar (32) DEFAULT NULL COMMENT '仓库类型' AFTER `warehouse_name`,
    ADD COLUMN IF NOT EXISTS `contact_person` varchar (50) DEFAULT NULL COMMENT '负责人' AFTER `warehouse_type`,
    ADD COLUMN IF NOT EXISTS `contact_phone` varchar (20) DEFAULT NULL COMMENT '联系电话' AFTER `contact_person`,
    ADD COLUMN IF NOT EXISTS `area` decimal (12,2) DEFAULT NULL COMMENT '面积' AFTER `address`,
    ADD COLUMN IF NOT EXISTS `capacity` int DEFAULT NULL COMMENT '容量' AFTER `area`,
    ADD COLUMN IF NOT EXISTS `sort_no` int NOT NULL DEFAULT 0 COMMENT '排序号' AFTER `status`,
    ADD COLUMN IF NOT EXISTS `remark` varchar (255) DEFAULT NULL COMMENT '备注' AFTER `sort_no`;

ALTER TABLE `location`
    ADD COLUMN IF NOT EXISTS `location_type` varchar (32) DEFAULT NULL COMMENT '库位类型' AFTER `location_name`,
    ADD COLUMN IF NOT EXISTS `area_code` varchar (32) DEFAULT NULL COMMENT '区域编码' AFTER `location_type`,
    ADD COLUMN IF NOT EXISTS `aisle_code` varchar (32) DEFAULT NULL COMMENT '巷道编码' AFTER `area_code`,
    ADD COLUMN IF NOT EXISTS `shelf_code` varchar (32) DEFAULT NULL COMMENT '货架编码' AFTER `aisle_code`,
    ADD COLUMN IF NOT EXISTS `bin_code` varchar (32) DEFAULT NULL COMMENT '货位编码' AFTER `shelf_code`,
    ADD COLUMN IF NOT EXISTS `allow_mixed_product` tinyint NOT NULL DEFAULT 0 COMMENT '是否允许混放' AFTER `bin_code`,
    ADD COLUMN IF NOT EXISTS `sort_no` int NOT NULL DEFAULT 0 COMMENT '排序号' AFTER `status`,
    ADD COLUMN IF NOT EXISTS `remark` varchar (255) DEFAULT NULL COMMENT '备注' AFTER `sort_no`;

ALTER TABLE `product`
    ADD COLUMN IF NOT EXISTS `barcode` varchar (64) DEFAULT NULL COMMENT '条码' AFTER `product_name`,
    ADD COLUMN IF NOT EXISTS `category_name` varchar (64) DEFAULT NULL COMMENT '分类名称' AFTER `barcode`,
    ADD COLUMN IF NOT EXISTS `brand_name` varchar (64) DEFAULT NULL COMMENT '品牌名称' AFTER `category_name`,
    ADD COLUMN IF NOT EXISTS `remark` varchar (255) DEFAULT NULL COMMENT '备注' AFTER `status`;

-- =========================
-- 3. 供应商、客户画像字段
-- =========================
ALTER TABLE `supplier`
    ADD COLUMN IF NOT EXISTS `supplier_type` varchar (32) DEFAULT NULL COMMENT '供应商类型' AFTER `supplier_name`,
    ADD COLUMN IF NOT EXISTS `supplier_level` varchar (16) DEFAULT NULL COMMENT '供应商等级' AFTER `supplier_type`,
    ADD COLUMN IF NOT EXISTS `settlement_method` varchar (32) DEFAULT NULL COMMENT '结算方式' AFTER `supplier_level`,
    ADD COLUMN IF NOT EXISTS `email` varchar (100) DEFAULT NULL COMMENT '邮箱' AFTER `contact_phone`,
    ADD COLUMN IF NOT EXISTS `tax_no` varchar (64) DEFAULT NULL COMMENT '税号' AFTER `email`,
    ADD COLUMN IF NOT EXISTS `bank_name` varchar (100) DEFAULT NULL COMMENT '开户行' AFTER `tax_no`,
    ADD COLUMN IF NOT EXISTS `bank_account` varchar (64) DEFAULT NULL COMMENT '银行账号' AFTER `bank_name`,
    ADD COLUMN IF NOT EXISTS `last_supply_time` datetime DEFAULT NULL COMMENT '最近供货时间' AFTER `address`,
    ADD COLUMN IF NOT EXISTS `remark` varchar (255) DEFAULT NULL COMMENT '备注' AFTER `status`;

ALTER TABLE `customer`
    ADD COLUMN IF NOT EXISTS `customer_level` varchar (16) DEFAULT NULL COMMENT '客户等级' AFTER `customer_name`,
    ADD COLUMN IF NOT EXISTS `industry` varchar (64) DEFAULT NULL COMMENT '所属行业' AFTER `customer_level`,
    ADD COLUMN IF NOT EXISTS `email` varchar (100) DEFAULT NULL COMMENT '邮箱' AFTER `contact_phone`,
    ADD COLUMN IF NOT EXISTS `credit_limit` decimal (12,2) NOT NULL DEFAULT 0.00 COMMENT '信用额度' AFTER `address`,
    ADD COLUMN IF NOT EXISTS `last_order_time` datetime DEFAULT NULL COMMENT '最近下单时间' AFTER `credit_limit`,
    ADD COLUMN IF NOT EXISTS `remark` varchar (255) DEFAULT NULL COMMENT '备注' AFTER `status`;

-- =========================
-- 4. 采购、销售业务状态字段
-- =========================
ALTER TABLE `purchase_order`
    ADD COLUMN IF NOT EXISTS `apply_in_status` varchar (20) NOT NULL DEFAULT 'NOT_APPLIED' COMMENT '入库申请状态' AFTER `in_status`,
    ADD COLUMN IF NOT EXISTS `apply_in_time` datetime DEFAULT NULL COMMENT '入库申请时间' AFTER `apply_in_status`,
    ADD COLUMN IF NOT EXISTS `apply_in_user` bigint DEFAULT NULL COMMENT '入库申请人' AFTER `apply_in_time`;

ALTER TABLE `sales_order`
    ADD COLUMN IF NOT EXISTS `apply_out_status` varchar (20) NOT NULL DEFAULT 'NOT_APPLIED' COMMENT '出库申请状态' AFTER `out_status`,
    ADD COLUMN IF NOT EXISTS `apply_out_time` datetime DEFAULT NULL COMMENT '出库申请时间' AFTER `apply_out_status`,
    ADD COLUMN IF NOT EXISTS `apply_out_user` bigint DEFAULT NULL COMMENT '出库申请人' AFTER `apply_out_time`;

-- =========================
-- 5. 单据辅助字段
-- =========================
ALTER TABLE `stock_in`
    ADD COLUMN IF NOT EXISTS `source_no` varchar (50) DEFAULT NULL COMMENT '来源单号' AFTER `source_id`,
    ADD COLUMN IF NOT EXISTS `supplier` varchar (100) DEFAULT NULL COMMENT '供应商名称快照' AFTER `supplier_id`;

ALTER TABLE `stock_out`
    ADD COLUMN IF NOT EXISTS `source_no` varchar (50) DEFAULT NULL COMMENT '来源单号' AFTER `source_id`,
    ADD COLUMN IF NOT EXISTS `customer` varchar (100) DEFAULT NULL COMMENT '客户名称快照' AFTER `customer_id`;

ALTER TABLE `inventory_flow`
    ADD COLUMN IF NOT EXISTS `source_no` varchar (64) DEFAULT NULL COMMENT '来源单号' AFTER `biz_item_id`;

ALTER TABLE `inventory_transfer`
    ADD COLUMN IF NOT EXISTS `total_num` int NOT NULL DEFAULT 0 COMMENT '调拨总数' AFTER `status`;

-- =========================
-- 6. 业务通知落库
-- =========================
CREATE TABLE IF NOT EXISTS `biz_notification`
(
    `id`
    bigint
    NOT
    NULL
    AUTO_INCREMENT
    COMMENT
    '通知ID',
    `msg_type`
    varchar
(
    50
) NOT NULL COMMENT '消息类型',
    `title` varchar
(
    100
) NOT NULL COMMENT '标题',
    `content` varchar
(
    500
) NOT NULL COMMENT '内容',
    `business_type` varchar
(
    50
) DEFAULT NULL COMMENT '业务类型',
    `business_id` bigint DEFAULT NULL COMMENT '业务ID',
    `business_no` varchar
(
    64
) DEFAULT NULL COMMENT '业务单号',
    `target_role` varchar
(
    32
) DEFAULT NULL COMMENT '目标角色',
    `target_user_id` bigint DEFAULT NULL COMMENT '目标用户ID',
    `is_read` tinyint NOT NULL DEFAULT 0 COMMENT '是否已读',
    `read_time` datetime DEFAULT NULL COMMENT '已读时间',
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY
(
    `id`
),
    KEY `idx_biz_notification_role`
(
    `target_role`
),
    KEY `idx_biz_notification_user`
(
    `target_user_id`
),
    KEY `idx_biz_notification_read`
(
    `is_read`
),
    KEY `idx_biz_notification_create_time`
(
    `create_time`
)
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE =utf8mb4_0900_ai_ci COMMENT='业务通知';

-- =========================
-- 7. 约束升级前检查
-- 下面两组约束会影响存量数据，请先检查再执行
-- =========================

-- 同一个库位只能存在一个商品
-- SELECT location_id, COUNT(*) AS cnt
-- FROM inventory
-- WHERE location_id IS NOT NULL
-- GROUP BY location_id
-- HAVING COUNT(*) > 1;
--
-- ALTER TABLE `inventory`
--   ADD UNIQUE KEY `uk_inventory_single_product_per_location` (`location_id`);

-- 同一来源单只能生成一张入库单 / 出库单
-- SELECT source_type, source_id, COUNT(*) AS cnt
-- FROM stock_in
-- WHERE source_id IS NOT NULL
-- GROUP BY source_type, source_id
-- HAVING COUNT(*) > 1;
--
-- SELECT source_type, source_id, COUNT(*) AS cnt
-- FROM stock_out
-- WHERE source_id IS NOT NULL
-- GROUP BY source_type, source_id
-- HAVING COUNT(*) > 1;
--
-- ALTER TABLE `stock_in`
--   ADD UNIQUE KEY `uk_stock_in_source` (`source_type`, `source_id`);
--
-- ALTER TABLE `stock_out`
--   ADD UNIQUE KEY `uk_stock_out_source` (`source_type`, `source_id`);

SET
FOREIGN_KEY_CHECKS = 1;
