SET NAMES utf8mb4;
SET
FOREIGN_KEY_CHECKS = 0;

-- 说明：
-- 本脚本默认你已经存在以下用户：
-- 10 = 仓库专员 CKZY01 / 张三
-- 11 = 采购专员 CGZY02 / 李四
-- 12 = 销售专员 XSZY03 / 王五
-- 13 = 管理员 admin / 李凤凤
--
-- 执行前请确认 user 表中这 4 条记录存在。

-- 清空非用户业务数据
DELETE
FROM `biz_notification`;
DELETE
FROM `stock_take_item`;
DELETE
FROM `stock_take`;
DELETE
FROM `inventory_transfer_item`;
DELETE
FROM `inventory_transfer`;
DELETE
FROM `stock_out_approval`;
DELETE
FROM `stock_out_item`;
DELETE
FROM `stock_out`;
DELETE
FROM `stock_in_approval`;
DELETE
FROM `stock_in_item`;
DELETE
FROM `stock_in`;
DELETE
FROM `sales_order_item`;
DELETE
FROM `sales_order`;
DELETE
FROM `purchase_order_item`;
DELETE
FROM `purchase_order`;
DELETE
FROM `inventory_flow`;
DELETE
FROM `inventory`;
DELETE
FROM `location`;
DELETE
FROM `system_setting`;
DELETE
FROM `customer`;
DELETE
FROM `supplier`;
DELETE
FROM `product`;
DELETE
FROM `warehouse`;

ALTER TABLE `warehouse` AUTO_INCREMENT = 1;
ALTER TABLE `location` AUTO_INCREMENT = 1;
ALTER TABLE `product` AUTO_INCREMENT = 1;
ALTER TABLE `supplier` AUTO_INCREMENT = 1;
ALTER TABLE `customer` AUTO_INCREMENT = 1;
ALTER TABLE `inventory` AUTO_INCREMENT = 1;
ALTER TABLE `inventory_flow` AUTO_INCREMENT = 1;
ALTER TABLE `purchase_order` AUTO_INCREMENT = 1;
ALTER TABLE `purchase_order_item` AUTO_INCREMENT = 1;
ALTER TABLE `sales_order` AUTO_INCREMENT = 1;
ALTER TABLE `sales_order_item` AUTO_INCREMENT = 1;
ALTER TABLE `stock_in` AUTO_INCREMENT = 1;
ALTER TABLE `stock_in_item` AUTO_INCREMENT = 1;
ALTER TABLE `stock_in_approval` AUTO_INCREMENT = 1;
ALTER TABLE `stock_out` AUTO_INCREMENT = 1;
ALTER TABLE `stock_out_item` AUTO_INCREMENT = 1;
ALTER TABLE `stock_out_approval` AUTO_INCREMENT = 1;
ALTER TABLE `inventory_transfer` AUTO_INCREMENT = 1;
ALTER TABLE `inventory_transfer_item` AUTO_INCREMENT = 1;
ALTER TABLE `stock_take` AUTO_INCREMENT = 1;
ALTER TABLE `stock_take_item` AUTO_INCREMENT = 1;
ALTER TABLE `system_setting` AUTO_INCREMENT = 1;
ALTER TABLE `biz_notification` AUTO_INCREMENT = 1;

-- 仓库
INSERT INTO `warehouse`
(`id`, `warehouse_code`, `warehouse_name`, `warehouse_type`, `contact_person`, `contact_phone`, `address`, `area`,
 `capacity`, `status`, `sort_no`, `remark`, `create_time`, `update_time`)
VALUES (1, 'WH001', '合肥一号仓', '成品仓', '张三', '13800000001', '安徽省合肥市包河区云谷路 88 号', 3200.00, 5000, 1,
        1, '主仓，承担采购入库与销售出库', '2026-04-01 08:30:00', '2026-04-23 16:20:00'),
       (2, 'WH002', '武汉二号仓', '分拨仓', '张三', '13800000001', '湖北省武汉市洪山区高新大道 66 号', 2600.00, 4200, 1,
        2, '华中区域分拨仓', '2026-04-01 08:35:00', '2026-04-23 16:20:00'),
       (3, 'WH003', '上海三号仓', '备件仓', '张三', '13800000001', '上海市浦东新区秀沿路 128 号', 1800.00, 2600, 1, 3,
        '华东备品备件仓', '2026-04-01 08:40:00', '2026-04-23 16:20:00');

-- 库位
INSERT INTO `location`
(`id`, `warehouse_id`, `location_code`, `location_name`, `location_type`, `area_code`, `aisle_code`, `shelf_code`,
 `bin_code`, `allow_mixed_product`, `status`, `sort_no`, `remark`, `create_time`, `update_time`)
VALUES (1, 1, 'HF-A-01-01', '合肥A区01货位', '平面库位', 'A', '01', '01', '01', 0, 1, 1, '打印纸区',
        '2026-04-01 09:00:00', '2026-04-23 10:00:00'),
       (2, 1, 'HF-A-01-02', '合肥A区02货位', '平面库位', 'A', '01', '01', '02', 0, 1, 2, '文具区',
        '2026-04-01 09:00:00', '2026-04-23 10:00:00'),
       (3, 1, 'HF-B-01-01', '合肥B区01货位', '高位货架', 'B', '01', '01', '01', 0, 1, 3, '设备区',
        '2026-04-01 09:05:00', '2026-04-23 10:00:00'),
       (4, 1, 'HF-B-01-02', '合肥B区02货位', '高位货架', 'B', '01', '01', '02', 0, 1, 4, '预留空库位',
        '2026-04-01 09:05:00', '2026-04-23 10:00:00'),
       (5, 2, 'WH-A-01-01', '武汉A区01货位', '平面库位', 'A', '01', '01', '01', 0, 1, 1, '办公耗材区',
        '2026-04-01 09:10:00', '2026-04-23 10:00:00'),
       (6, 2, 'WH-A-01-02', '武汉A区02货位', '平面库位', 'A', '01', '01', '02', 0, 1, 2, '网络设备区',
        '2026-04-01 09:10:00', '2026-04-23 10:00:00'),
       (7, 2, 'WH-B-01-01', '武汉B区01货位', '高位货架', 'B', '01', '01', '01', 0, 1, 3, '电脑区',
        '2026-04-01 09:15:00', '2026-04-23 10:00:00'),
       (8, 2, 'WH-B-01-02', '武汉B区02货位', '高位货架', 'B', '01', '01', '02', 0, 1, 4, '预留空库位',
        '2026-04-01 09:15:00', '2026-04-23 10:00:00'),
       (9, 3, 'SH-A-01-01', '上海A区01货位', '平面库位', 'A', '01', '01', '01', 0, 1, 1, '备件区',
        '2026-04-01 09:20:00', '2026-04-23 10:00:00'),
       (10, 3, 'SH-A-01-02', '上海A区02货位', '平面库位', 'A', '01', '01', '02', 0, 1, 2, '空库位',
        '2026-04-01 09:20:00', '2026-04-23 10:00:00'),
       (11, 3, 'SH-B-01-01', '上海B区01货位', '高位货架', 'B', '01', '01', '01', 0, 1, 3, '空库位',
        '2026-04-01 09:25:00', '2026-04-23 10:00:00'),
       (12, 3, 'SH-B-01-02', '上海B区02货位', '高位货架', 'B', '01', '01', '02', 0, 1, 4, '停用库位',
        '2026-04-01 09:25:00', '2026-04-23 10:00:00');

UPDATE `location`
SET `status` = 0,
    `remark` = '停用测试库位'
WHERE `id` = 12;

-- 商品
INSERT INTO `product`
(`id`, `sku_code`, `product_name`, `barcode`, `category_name`, `brand_name`, `spec`, `unit`, `sale_price`,
 `purchase_price`, `safe_stock`, `status`, `remark`, `create_time`, `update_time`)
VALUES (1, 'SKU0001', 'A4打印纸', '690100000001', '办公耗材', '晨光', '70g / 500张', '箱', 145.00, 96.00, 20, 1,
        '高频周转商品', '2026-04-01 10:00:00', '2026-04-23 09:00:00'),
       (2, 'SKU0002', '中性笔', '690100000002', '办公耗材', '得力', '0.5mm / 12支', '盒', 32.00, 18.50, 30, 1,
        '蓝黑签字笔', '2026-04-01 10:05:00', '2026-04-23 09:00:00'),
       (3, 'SKU0003', '文件夹', '690100000003', '办公用品', '齐心', 'A4 双夹', '个', 12.00, 6.80, 50, 1, '档案整理用品',
        '2026-04-01 10:10:00', '2026-04-23 09:00:00'),
       (4, 'SKU0004', '笔记本电脑', '690100000004', '电子设备', '联想', '14英寸 i5 / 16G / 512G', '台', 4899.00,
        4200.00, 5, 1, '销售主力机型', '2026-04-01 10:15:00', '2026-04-23 09:00:00'),
       (5, 'SKU0005', '企业级路由器', '690100000005', '网络设备', '华为', '千兆双WAN', '台', 899.00, 680.00, 8, 1,
        '网络设备商品', '2026-04-01 10:20:00', '2026-04-23 09:00:00'),
       (6, 'SKU0006', '扫码枪', '690100000006', '仓储设备', '霍尼韦尔', '有线二维', '把', 399.00, 255.00, 6, 1,
        '仓库作业设备', '2026-04-01 10:25:00', '2026-04-23 09:00:00');

-- 供应商
INSERT INTO `supplier`
(`id`, `supplier_code`, `supplier_name`, `supplier_type`, `supplier_level`, `settlement_method`, `contact_person`,
 `contact_phone`, `email`, `tax_no`, `bank_name`, `bank_account`, `address`, `last_supply_time`, `status`, `remark`,
 `create_time`, `update_time`)
VALUES (1, 'GYS000001', '合肥乐乐有限公司', '生产商', 'A', '现结', '李乐乐', '15685469654', 'service@lele.com',
        '91340100LELE001', '招商银行合肥分行', '622588880001', '安徽合肥蜀山区长江西路 18 号', '2026-04-22 09:30:00', 1,
        '办公耗材主供应商', '2026-04-01 11:00:00', '2026-04-23 09:30:00'),
       (2, 'GYS000002', '武汉德法有限公司', '生产商', 'B', '月结30天', '赵有德', '15896542365', 'sale@defa.com',
        '91420100DEFA002', '工商银行武汉分行', '622200880002', '湖北武汉洪山区关山大道 66 号', '2026-04-21 17:00:00', 1,
        '电子设备与网络设备供应商', '2026-04-01 11:10:00', '2026-04-23 09:30:00'),
       (3, 'GYS000003', '不惑有限教育集团', '服务商', 'C', '现结', '王不惑', '19999999999', 'bd@buhuo.com',
        '91340100BUHUO03', '中国银行合肥分行', '621660880003', '安徽合肥包河区紫云路 288 号', '2026-04-23 09:59:00', 1,
        '教育用品与办公文具合作方', '2026-04-01 11:20:00', '2026-04-23 09:59:00');

-- 客户
INSERT INTO `customer`
(`id`, `customer_code`, `customer_name`, `customer_level`, `industry`, `contact_person`, `contact_phone`, `email`,
 `address`, `credit_limit`, `last_order_time`, `status`, `remark`, `create_time`, `update_time`)
VALUES (1, 'KH000001', '合肥晨光商贸', 'A', '教育培训', '张三', '13800000001', 'zhangsan@chenguang.com',
        '安徽合肥包河区天山路 99 号', 50000.00, '2026-04-23 16:10:00', 1, '高频复购客户', '2026-04-01 13:00:00',
        '2026-04-23 16:10:00'),
       (2, 'KH000002', '武汉启航科技', 'B', '信息技术', '李四', '13800000002', 'lisi@qihang.com',
        '湖北武汉洪山区珞喻路 188 号', 30000.00, '2026-04-22 14:20:00', 1, '网络设备客户', '2026-04-01 13:10:00',
        '2026-04-22 14:20:00'),
       (3, 'KH000003', '上海远见企业服务', 'C', '企业服务', '王五', '13800000003', 'wangwu@yuanjian.com',
        '上海浦东新区张江路 66 号', 20000.00, '2026-04-20 10:30:00', 1, '偶发采购客户', '2026-04-01 13:20:00',
        '2026-04-20 10:30:00');

-- 库存
INSERT INTO `inventory`
(`id`, `product_id`, `warehouse_id`, `location_id`, `stock_num`, `locked_num`, `create_time`, `update_time`)
VALUES (1, 1, 1, 1, 180, 10, '2026-04-10 09:00:00', '2026-04-23 11:00:00'),
       (2, 2, 1, 2, 260, 0, '2026-04-10 09:10:00', '2026-04-23 11:00:00'),
       (3, 4, 1, 3, 18, 2, '2026-04-10 09:20:00', '2026-04-23 11:00:00'),
       (4, 1, 2, 5, 120, 0, '2026-04-10 09:30:00', '2026-04-23 11:00:00'),
       (5, 5, 2, 6, 46, 4, '2026-04-10 09:40:00', '2026-04-23 11:00:00'),
       (6, 6, 2, 7, 15, 0, '2026-04-10 09:50:00', '2026-04-23 11:00:00'),
       (7, 3, 3, 9, 90, 0, '2026-04-10 10:00:00', '2026-04-23 11:00:00');

-- 库存流水
INSERT INTO `inventory_flow`
(`id`, `biz_type`, `biz_id`, `biz_item_id`, `source_no`, `product_id`, `warehouse_id`, `location_id`, `change_num`,
 `before_stock`, `after_stock`, `operator_id`, `remark`, `create_time`)
VALUES (1, 'PURCHASE_IN', 1, 1, 'PO202604180001', 1, 1, 1, 100, 80, 180, 10, '采购入库确认', '2026-04-18 10:15:00'),
       (2, 'PURCHASE_IN', 1, 2, 'PO202604180001', 2, 1, 2, 120, 140, 260, 10, '采购入库确认', '2026-04-18 10:18:00'),
       (3, 'PURCHASE_IN', 2, 3, 'PO202604190001', 4, 1, 3, 8, 10, 18, 10, '采购入库确认', '2026-04-19 11:20:00'),
       (4, 'PURCHASE_IN', 3, 4, 'PO202604200001', 5, 2, 6, 20, 26, 46, 10, '采购入库确认', '2026-04-20 15:00:00'),
       (5, 'PURCHASE_IN', 4, 5, 'PO202604210001', 6, 2, 7, 5, 10, 15, 10, '采购入库确认', '2026-04-21 09:40:00'),
       (6, 'SALE_OUT', 1, 1, 'SO202604220001', 1, 1, 1, -20, 200, 180, 10, '销售出库确认', '2026-04-22 14:30:00'),
       (7, 'SALE_OUT', 1, 2, 'SO202604220001', 4, 1, 3, -2, 20, 18, 10, '销售出库确认', '2026-04-22 14:35:00'),
       (8, 'SALE_OUT', 2, 3, 'SO202604230001', 3, 3, 9, -10, 100, 90, 10, '销售出库确认', '2026-04-23 16:15:00'),
       (9, 'TRANSFER_OUT', 1, 1, 'TR202604230001', 1, 1, 1, -20, 200, 180, 10, '库存调拨调出', '2026-04-23 09:20:00'),
       (10, 'TRANSFER_IN', 1, 1, 'TR202604230001', 1, 2, 5, 20, 100, 120, 10, '库存调拨调入', '2026-04-23 09:25:00');

-- 采购单
INSERT INTO `purchase_order`
(`id`, `order_no`, `supplier_id`, `warehouse_id`, `order_date`, `expected_arrival_date`, `total_amount`, `status`,
 `in_status`, `apply_in_status`, `apply_in_time`, `apply_in_user`, `remark`, `create_user`, `audit_user`, `audit_time`,
 `audit_remark`, `create_time`, `update_user`, `update_time`, `is_deleted`)
VALUES (1, 'PO202604180001', 1, 1, '2026-04-18 09:20:00', '2026-04-19 09:00:00', 3180.00, 'FINISHED', 'ALL_IN',
        'APPLIED', '2026-04-18 09:50:00', 11, '办公耗材补货', 11, 13, '2026-04-18 09:40:00', '同意采购',
        '2026-04-18 09:20:00', 13, '2026-04-18 10:20:00', 0),
       (2, 'PO202604190001', 2, 1, '2026-04-19 10:00:00', '2026-04-20 10:00:00', 33600.00, 'FINISHED', 'ALL_IN',
        'APPLIED', '2026-04-19 10:40:00', 11, '笔记本电脑补货', 11, 13, '2026-04-19 10:20:00', '同意采购',
        '2026-04-19 10:00:00', 13, '2026-04-19 11:30:00', 0),
       (3, 'PO202604200001', 2, 2, '2026-04-20 13:30:00', '2026-04-21 10:00:00', 13600.00, 'FINISHED', 'ALL_IN',
        'APPLIED', '2026-04-20 14:00:00', 11, '路由器补货', 11, 13, '2026-04-20 13:50:00', '同意采购',
        '2026-04-20 13:30:00', 13, '2026-04-20 15:10:00', 0),
       (4, 'PO202604210001', 2, 2, '2026-04-21 09:00:00', '2026-04-22 09:00:00', 1275.00, 'FINISHED', 'ALL_IN',
        'APPLIED', '2026-04-21 09:20:00', 11, '扫码枪采购', 11, 13, '2026-04-21 09:10:00', '同意采购',
        '2026-04-21 09:00:00', 13, '2026-04-21 09:45:00', 0),
       (5, 'PO202604230001', 3, 1, '2026-04-23 10:10:00', '2026-04-25 10:00:00', 1000.00, 'APPROVED', 'NOT_IN',
        'NOT_APPLIED', NULL, NULL, '文件夹补货待入库', 11, 13, '2026-04-23 10:30:00', '同意采购', '2026-04-23 10:10:00',
        13, '2026-04-23 10:30:00', 0),
       (6, 'PO202604240001', 1, 1, '2026-04-24 09:10:00', '2026-04-26 09:00:00', 1920.00, 'PENDING', 'NOT_IN',
        'NOT_APPLIED', NULL, NULL, 'A4 打印纸采购待审核', 11, NULL, NULL, NULL, '2026-04-24 09:10:00', 11,
        '2026-04-24 09:10:00', 0);

-- 采购单明细
INSERT INTO `purchase_order_item`
(`id`, `order_id`, `product_id`, `product_name`, `sku_code`, `spec`, `unit`, `quantity`, `unit_price`, `subtotal`,
 `received_qty`, `sort_no`, `create_time`, `update_time`, `is_deleted`)
VALUES (1, 1, 1, 'A4打印纸', 'SKU0001', '70g / 500张', '箱', 20, 96.00, 1920.00, 20, 1, '2026-04-18 09:20:00',
        '2026-04-18 10:15:00', 0),
       (2, 1, 2, '中性笔', 'SKU0002', '0.5mm / 12支', '盒', 68, 18.50, 1258.00, 68, 2, '2026-04-18 09:20:00',
        '2026-04-18 10:18:00', 0),
       (3, 2, 4, '笔记本电脑', 'SKU0004', '14英寸 i5 / 16G / 512G', '台', 8, 4200.00, 33600.00, 8, 1,
        '2026-04-19 10:00:00', '2026-04-19 11:20:00', 0),
       (4, 3, 5, '企业级路由器', 'SKU0005', '千兆双WAN', '台', 20, 680.00, 13600.00, 20, 1, '2026-04-20 13:30:00',
        '2026-04-20 15:00:00', 0),
       (5, 4, 6, '扫码枪', 'SKU0006', '有线二维', '把', 5, 255.00, 1275.00, 5, 1, '2026-04-21 09:00:00',
        '2026-04-21 09:40:00', 0),
       (6, 5, 3, '文件夹', 'SKU0003', 'A4 双夹', '个', 100, 10.00, 1000.00, 0, 1, '2026-04-23 10:10:00',
        '2026-04-23 10:10:00', 0),
       (7, 6, 1, 'A4打印纸', 'SKU0001', '70g / 500张', '箱', 20, 96.00, 1920.00, 0, 1, '2026-04-24 09:10:00',
        '2026-04-24 09:10:00', 0);

-- 销售单
INSERT INTO `sales_order`
(`id`, `order_no`, `customer_id`, `warehouse_id`, `order_date`, `total_amount`, `status`, `out_status`,
 `apply_out_status`, `apply_out_time`, `apply_out_user`, `remark`, `create_user`, `audit_user`, `audit_time`,
 `audit_remark`, `create_time`, `update_user`, `update_time`, `is_deleted`)
VALUES (1, 'SO202604220001', 1, 1, '2026-04-22 13:30:00', 12778.00, 'FINISHED', 'ALL_OUT', 'APPLIED',
        '2026-04-22 14:00:00', 12, '晨光商贸办公设备采购', 12, 13, '2026-04-22 13:50:00', '同意销售',
        '2026-04-22 13:30:00', 13, '2026-04-22 14:40:00', 0),
       (2, 'SO202604230001', 3, 3, '2026-04-23 15:20:00', 120.00, 'FINISHED', 'ALL_OUT', 'APPLIED',
        '2026-04-23 15:50:00', 12, '文件夹出库', 12, 13, '2026-04-23 15:40:00', '同意销售', '2026-04-23 15:20:00', 13,
        '2026-04-23 16:20:00', 0),
       (3, 'SO202604240001', 2, 2, '2026-04-24 10:00:00', 1798.00, 'APPROVED', 'NOT_OUT', 'NOT_APPLIED', NULL, NULL,
        '武汉客户路由器采购，待出库', 12, 13, '2026-04-24 10:15:00', '同意销售', '2026-04-24 10:00:00', 13,
        '2026-04-24 10:15:00', 0),
       (4, 'SO202604240002', 1, 1, '2026-04-24 11:10:00', 290.00, 'PENDING', 'NOT_OUT', 'NOT_APPLIED', NULL, NULL,
        'A4打印纸待审核销售单', 12, NULL, NULL, NULL, '2026-04-24 11:10:00', 12, '2026-04-24 11:10:00', 0);

-- 销售单明细
INSERT INTO `sales_order_item`
(`id`, `order_id`, `product_id`, `product_name`, `sku_code`, `spec`, `unit`, `quantity`, `unit_price`, `subtotal`,
 `shipped_qty`, `sort_no`, `create_time`, `update_time`, `is_deleted`)
VALUES (1, 1, 1, 'A4打印纸', 'SKU0001', '70g / 500张', '箱', 20, 145.00, 2900.00, 20, 1, '2026-04-22 13:30:00',
        '2026-04-22 14:30:00', 0),
       (2, 1, 4, '笔记本电脑', 'SKU0004', '14英寸 i5 / 16G / 512G', '台', 2, 4939.00, 9878.00, 2, 2,
        '2026-04-22 13:30:00', '2026-04-22 14:35:00', 0),
       (3, 2, 3, '文件夹', 'SKU0003', 'A4 双夹', '个', 10, 12.00, 120.00, 10, 1, '2026-04-23 15:20:00',
        '2026-04-23 16:15:00', 0),
       (4, 3, 5, '企业级路由器', 'SKU0005', '千兆双WAN', '台', 2, 899.00, 1798.00, 0, 1, '2026-04-24 10:00:00',
        '2026-04-24 10:00:00', 0),
       (5, 4, 1, 'A4打印纸', 'SKU0001', '70g / 500张', '箱', 2, 145.00, 290.00, 0, 1, '2026-04-24 11:10:00',
        '2026-04-24 11:10:00', 0);

-- 入库单
INSERT INTO `stock_in`
(`id`, `in_no`, `source_type`, `source_id`, `source_no`, `warehouse_id`, `supplier_id`, `supplier`, `total_num`,
 `status`, `remark`, `create_user`, `approve_user`, `approve_time`, `create_time`, `update_time`)
VALUES (1, 'IN202604180001', 'PURCHASE', 1, 'PO202604180001', 1, 1, '合肥乐乐有限公司', 88, 'DONE', '采购入库完成', 11,
        10, '2026-04-18 10:15:00', '2026-04-18 09:50:00', '2026-04-18 10:15:00'),
       (2, 'IN202604190001', 'PURCHASE', 2, 'PO202604190001', 1, 2, '武汉德法有限公司', 8, 'DONE', '笔记本电脑入库完成',
        11, 10, '2026-04-19 11:20:00', '2026-04-19 10:40:00', '2026-04-19 11:20:00'),
       (3, 'IN202604200001', 'PURCHASE', 3, 'PO202604200001', 2, 2, '武汉德法有限公司', 20, 'DONE', '路由器入库完成',
        11, 10, '2026-04-20 15:00:00', '2026-04-20 14:00:00', '2026-04-20 15:00:00'),
       (4, 'IN202604210001', 'PURCHASE', 4, 'PO202604210001', 2, 2, '武汉德法有限公司', 5, 'DONE', '扫码枪入库完成', 11,
        10, '2026-04-21 09:40:00', '2026-04-21 09:20:00', '2026-04-21 09:40:00'),
       (5, 'IN202604240001', 'OTHER', NULL, NULL, 1, NULL, '盘点补录', 12, 'NEW', '其他入库待确认', 10, NULL, NULL,
        '2026-04-24 13:00:00', '2026-04-24 13:00:00');

INSERT INTO `stock_in_item`
(`id`, `stock_in_id`, `source_item_id`, `product_id`, `product_name`, `sku_code`, `spec`, `unit`, `quantity`,
 `location_id`)
VALUES (1, 1, 1, 1, 'A4打印纸', 'SKU0001', '70g / 500张', '箱', 20, 1),
       (2, 1, 2, 2, '中性笔', 'SKU0002', '0.5mm / 12支', '盒', 68, 2),
       (3, 2, 3, 4, '笔记本电脑', 'SKU0004', '14英寸 i5 / 16G / 512G', '台', 8, 3),
       (4, 3, 4, 5, '企业级路由器', 'SKU0005', '千兆双WAN', '台', 20, 6),
       (5, 4, 5, 6, '扫码枪', 'SKU0006', '有线二维', '把', 5, 7),
       (6, 5, NULL, 3, '文件夹', 'SKU0003', 'A4 双夹', '个', 12, 4);

INSERT INTO `stock_in_approval`
(`id`, `stock_in_id`, `approver_id`, `approval_status`, `approval_time`, `approval_comment`, `create_time`)
VALUES (1, 1, 10, 'APPROVED', '2026-04-18 10:15:00', '入库确认完成', '2026-04-18 10:15:00'),
       (2, 2, 10, 'APPROVED', '2026-04-19 11:20:00', '入库确认完成', '2026-04-19 11:20:00'),
       (3, 3, 10, 'APPROVED', '2026-04-20 15:00:00', '入库确认完成', '2026-04-20 15:00:00'),
       (4, 4, 10, 'APPROVED', '2026-04-21 09:40:00', '入库确认完成', '2026-04-21 09:40:00');

-- 出库单
INSERT INTO `stock_out`
(`id`, `out_no`, `source_type`, `source_id`, `source_no`, `warehouse_id`, `customer_id`, `customer`, `total_num`,
 `status`, `remark`, `create_user`, `approve_user`, `approve_time`, `create_time`, `update_time`)
VALUES (1, 'OUT202604220001', 'SALES', 1, 'SO202604220001', 1, 1, '合肥晨光商贸', 22, 'DONE', '销售出库完成', 12, 10,
        '2026-04-22 14:35:00', '2026-04-22 14:00:00', '2026-04-22 14:35:00'),
       (2, 'OUT202604230001', 'SALES', 2, 'SO202604230001', 3, 3, '上海远见企业服务', 10, 'DONE', '文件夹销售出库完成',
        12, 10, '2026-04-23 16:15:00', '2026-04-23 15:50:00', '2026-04-23 16:15:00'),
       (3, 'OUT202604240001', 'OTHER', NULL, NULL, 2, NULL, '调拨预留', 1, 'NEW', '其他出库待确认', 10, NULL, NULL,
        '2026-04-24 14:20:00', '2026-04-24 14:20:00');

INSERT INTO `stock_out_item`
(`id`, `stock_out_id`, `source_item_id`, `product_id`, `product_name`, `sku_code`, `spec`, `unit`, `quantity`,
 `location_id`)
VALUES (1, 1, 1, 1, 'A4打印纸', 'SKU0001', '70g / 500张', '箱', 20, 1),
       (2, 1, 2, 4, '笔记本电脑', 'SKU0004', '14英寸 i5 / 16G / 512G', '台', 2, 3),
       (3, 2, 3, 3, '文件夹', 'SKU0003', 'A4 双夹', '个', 10, 9),
       (4, 3, NULL, 5, '企业级路由器', 'SKU0005', '千兆双WAN', '台', 1, 6);

INSERT INTO `stock_out_approval`
(`id`, `stock_out_id`, `approver_id`, `approval_status`, `approval_time`, `approval_comment`, `create_time`)
VALUES (1, 1, 10, 'APPROVED', '2026-04-22 14:35:00', '出库确认完成', '2026-04-22 14:35:00'),
       (2, 2, 10, 'APPROVED', '2026-04-23 16:15:00', '出库确认完成', '2026-04-23 16:15:00');

-- 调拨单
INSERT INTO `inventory_transfer`
(`id`, `transfer_no`, `transfer_date`, `status`, `total_num`, `remark`, `create_user`, `approve_user`, `approve_time`,
 `create_time`, `update_time`)
VALUES (1, 'TR202604230001', '2026-04-23 09:15:00', 'DONE', 20, '合肥一号仓向武汉二号仓调拨 A4打印纸', 10, 13,
        '2026-04-23 09:18:00', '2026-04-23 09:15:00', '2026-04-23 09:25:00'),
       (2, 'TR202604240001', '2026-04-24 15:10:00', 'PENDING', 5, '武汉二号仓向上海三号仓调拨扫码枪', 10, NULL, NULL,
        '2026-04-24 15:10:00', '2026-04-24 15:10:00');

INSERT INTO `inventory_transfer_item`
(`id`, `transfer_id`, `product_id`, `product_name`, `sku_code`, `spec`, `unit`, `quantity`, `from_warehouse_id`,
 `from_location_id`, `to_warehouse_id`, `to_location_id`)
VALUES (1, 1, 1, 'A4打印纸', 'SKU0001', '70g / 500张', '箱', 20, 1, 1, 2, 5),
       (2, 2, 6, '扫码枪', 'SKU0006', '有线二维', '把', 5, 2, 7, 3, 10);

-- 盘点单
INSERT INTO `stock_take`
(`id`, `take_no`, `warehouse_id`, `status`, `remark`, `create_user`, `approve_user`, `approve_time`, `create_time`,
 `update_time`)
VALUES (1, 'TK202604230001', 1, 'CONFIRMED', '月度抽盘', 10, 13, '2026-04-23 18:20:00', '2026-04-23 17:30:00',
        '2026-04-23 18:20:00'),
       (2, 'TK202604240001', 2, 'NEW', '武汉仓待盘点', 10, NULL, NULL, '2026-04-24 16:00:00', '2026-04-24 16:00:00');

INSERT INTO `stock_take_item`
(`id`, `stock_take_id`, `product_id`, `location_id`, `system_stock`, `real_stock`, `diff_num`, `remark`)
VALUES (1, 1, 1, 1, 180, 180, 0, '盘点一致'),
       (2, 1, 2, 2, 260, 258, -2, '发现少量差异，待复核'),
       (3, 2, 5, 6, 46, 46, 0, '待确认');

-- 系统设置
INSERT INTO `system_setting`
(`id`, `setting_key`, `setting_value`, `description`, `update_user`, `update_time`)
VALUES (1, 'WMS_ALLOW_MIXED_LOCATION', '0', '0 表示一个库位只允许一个商品', 13, '2026-04-23 08:00:00'),
       (2, 'WMS_DEFAULT_SUPPLIER_LEVEL', 'C', '默认供应商等级', 13, '2026-04-23 08:00:00'),
       (3, 'WMS_DEFAULT_CUSTOMER_LEVEL', 'C', '默认客户等级', 13, '2026-04-23 08:00:00'),
       (4, 'WMS_REPORT_RANGE_DAYS', '7', '报表默认统计天数', 13, '2026-04-23 08:00:00');

-- 通知
INSERT INTO `biz_notification`
(`id`, `message_type`, `title`, `content`, `business_type`, `business_id`, `business_no`, `target_role`,
 `target_user_id`, `route_path`, `read_status`, `read_time`, `create_time`)
VALUES (1, 'STOCK_IN_CONFIRMED', '入库已完成', '采购单 PO202604210001 已完成入库确认', 'STOCK_IN', 4, 'IN202604210001',
        'Purchasing Staff', 11, '/stockInApproval', 0, NULL, '2026-04-21 09:45:00'),
       (2, 'STOCK_OUT_CONFIRMED', '出库已完成', '销售单 SO202604230001 已完成出库确认', 'STOCK_OUT', 2,
        'OUT202604230001', 'Sales Staff', 12, '/stockOutApproval', 0, NULL, '2026-04-23 16:20:00'),
       (3, 'PURCHASE_PENDING', '待审核采购单', '采购单 PO202604240001 等待管理员审核', 'PURCHASE', 6, 'PO202604240001',
        'Administrator', 13, '/purchase', 0, NULL, '2026-04-24 09:12:00'),
       (4, 'SALES_PENDING', '待审核销售单', '销售单 SO202604240002 等待管理员审核', 'SALES', 4, 'SO202604240002',
        'Administrator', 13, '/sales', 0, NULL, '2026-04-24 11:12:00');

SET
FOREIGN_KEY_CHECKS = 1;
