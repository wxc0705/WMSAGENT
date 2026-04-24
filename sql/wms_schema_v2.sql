SET NAMES utf8mb4;
SET
FOREIGN_KEY_CHECKS = 0;

DROP TABLE IF EXISTS `biz_notification`;
DROP TABLE IF EXISTS `stock_take_item`;
DROP TABLE IF EXISTS `stock_take`;
DROP TABLE IF EXISTS `stock_out_approval`;
DROP TABLE IF EXISTS `stock_out_item`;
DROP TABLE IF EXISTS `stock_out`;
DROP TABLE IF EXISTS `stock_in_approval`;
DROP TABLE IF EXISTS `stock_in_item`;
DROP TABLE IF EXISTS `stock_in`;
DROP TABLE IF EXISTS `inventory_transfer_item`;
DROP TABLE IF EXISTS `inventory_transfer`;
DROP TABLE IF EXISTS `sales_order_item`;
DROP TABLE IF EXISTS `sales_order`;
DROP TABLE IF EXISTS `purchase_order_item`;
DROP TABLE IF EXISTS `purchase_order`;
DROP TABLE IF EXISTS `inventory_flow`;
DROP TABLE IF EXISTS `inventory`;
DROP TABLE IF EXISTS `location`;
DROP TABLE IF EXISTS `system_setting`;
DROP TABLE IF EXISTS `customer`;
DROP TABLE IF EXISTS `supplier`;
DROP TABLE IF EXISTS `product`;
DROP TABLE IF EXISTS `warehouse`;
DROP TABLE IF EXISTS `user`;

CREATE TABLE `user`
(
    `id`              bigint       NOT NULL AUTO_INCREMENT,
    `username`        varchar(50)  NOT NULL,
    `password`        varchar(100) NOT NULL,
    `real_name`       varchar(50)           DEFAULT NULL,
    `role`            varchar(32)  NOT NULL DEFAULT 'Warehouse Staff',
    `status`          tinyint      NOT NULL DEFAULT 1,
    `phone`           varchar(20)           DEFAULT NULL,
    `email`           varchar(100)          DEFAULT NULL,
    `avatar`          varchar(255)          DEFAULT NULL,
    `remark`          varchar(255)          DEFAULT NULL,
    `last_login_time` datetime              DEFAULT NULL,
    `last_login_ip`   varchar(64)           DEFAULT NULL,
    `create_time`     datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_time`     datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_username` (`username`),
    KEY               `idx_user_role` (`role`),
    KEY               `idx_user_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='system users';

CREATE TABLE `warehouse`
(
    `id`             bigint       NOT NULL AUTO_INCREMENT,
    `warehouse_code` varchar(50)  NOT NULL,
    `warehouse_name` varchar(100) NOT NULL,
    `warehouse_type` varchar(32)           DEFAULT NULL,
    `contact_person` varchar(50)           DEFAULT NULL,
    `contact_phone`  varchar(20)           DEFAULT NULL,
    `address`        varchar(255)          DEFAULT NULL,
    `area`           decimal(12, 2)        DEFAULT NULL,
    `capacity`       int                   DEFAULT NULL,
    `status`         tinyint      NOT NULL DEFAULT 1,
    `sort_no`        int          NOT NULL DEFAULT 0,
    `remark`         varchar(255)          DEFAULT NULL,
    `create_time`    datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_time`    datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_warehouse_code` (`warehouse_code`),
    KEY              `idx_warehouse_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='warehouses';

CREATE TABLE `location`
(
    `id`                  bigint      NOT NULL AUTO_INCREMENT,
    `warehouse_id`        bigint      NOT NULL,
    `location_code`       varchar(50) NOT NULL,
    `location_name`       varchar(100)         DEFAULT NULL,
    `location_type`       varchar(32)          DEFAULT NULL,
    `area_code`           varchar(32)          DEFAULT NULL,
    `aisle_code`          varchar(32)          DEFAULT NULL,
    `shelf_code`          varchar(32)          DEFAULT NULL,
    `bin_code`            varchar(32)          DEFAULT NULL,
    `allow_mixed_product` tinyint     NOT NULL DEFAULT 0,
    `status`              tinyint     NOT NULL DEFAULT 1,
    `sort_no`             int         NOT NULL DEFAULT 0,
    `remark`              varchar(255)         DEFAULT NULL,
    `create_time`         datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_time`         datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_location_code` (`location_code`),
    KEY                   `idx_location_warehouse` (`warehouse_id`),
    KEY                   `idx_location_status` (`status`),
    CONSTRAINT `fk_location_warehouse` FOREIGN KEY (`warehouse_id`) REFERENCES `warehouse` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='warehouse locations';

CREATE TABLE `product`
(
    `id`             bigint         NOT NULL AUTO_INCREMENT,
    `sku_code`       varchar(50)    NOT NULL,
    `product_name`   varchar(100)   NOT NULL,
    `barcode`        varchar(64)             DEFAULT NULL,
    `category_name`  varchar(64)             DEFAULT NULL,
    `brand_name`     varchar(64)             DEFAULT NULL,
    `spec`           varchar(100)            DEFAULT NULL,
    `unit`           varchar(20)             DEFAULT NULL,
    `sale_price`     decimal(10, 2) NOT NULL DEFAULT 0.00,
    `purchase_price` decimal(10, 2) NOT NULL DEFAULT 0.00,
    `safe_stock`     int            NOT NULL DEFAULT 0,
    `status`         tinyint        NOT NULL DEFAULT 1,
    `remark`         varchar(255)            DEFAULT NULL,
    `create_time`    datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_time`    datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_product_sku_code` (`sku_code`),
    UNIQUE KEY `uk_product_barcode` (`barcode`),
    KEY              `idx_product_status` (`status`),
    KEY              `idx_product_category` (`category_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='products';

CREATE TABLE `supplier`
(
    `id`                bigint       NOT NULL AUTO_INCREMENT,
    `supplier_code`     varchar(50)  NOT NULL,
    `supplier_name`     varchar(100) NOT NULL,
    `supplier_type`     varchar(32)           DEFAULT NULL,
    `supplier_level`    varchar(16)           DEFAULT NULL,
    `settlement_method` varchar(32)           DEFAULT NULL,
    `contact_person`    varchar(50)           DEFAULT NULL,
    `contact_phone`     varchar(20)           DEFAULT NULL,
    `email`             varchar(100)          DEFAULT NULL,
    `tax_no`            varchar(64)           DEFAULT NULL,
    `bank_name`         varchar(100)          DEFAULT NULL,
    `bank_account`      varchar(64)           DEFAULT NULL,
    `address`           varchar(255)          DEFAULT NULL,
    `last_supply_time`  datetime              DEFAULT NULL,
    `status`            tinyint      NOT NULL DEFAULT 1,
    `remark`            varchar(255)          DEFAULT NULL,
    `create_time`       datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_time`       datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_supplier_code` (`supplier_code`),
    KEY                 `idx_supplier_name` (`supplier_name`),
    KEY                 `idx_supplier_status` (`status`),
    KEY                 `idx_supplier_type` (`supplier_type`),
    KEY                 `idx_supplier_level` (`supplier_level`),
    KEY                 `idx_supplier_last_supply_time` (`last_supply_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='suppliers';

CREATE TABLE `customer`
(
    `id`              bigint         NOT NULL AUTO_INCREMENT,
    `customer_code`   varchar(50)    NOT NULL,
    `customer_name`   varchar(100)   NOT NULL,
    `customer_level`  varchar(16)             DEFAULT NULL,
    `industry`        varchar(64)             DEFAULT NULL,
    `contact_person`  varchar(50)             DEFAULT NULL,
    `contact_phone`   varchar(20)             DEFAULT NULL,
    `email`           varchar(100)            DEFAULT NULL,
    `address`         varchar(255)            DEFAULT NULL,
    `credit_limit`    decimal(12, 2) NOT NULL DEFAULT 0.00,
    `last_order_time` datetime                DEFAULT NULL,
    `status`          tinyint        NOT NULL DEFAULT 1,
    `remark`          varchar(255)            DEFAULT NULL,
    `create_time`     datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_time`     datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_customer_code` (`customer_code`),
    KEY               `idx_customer_name` (`customer_name`),
    KEY               `idx_customer_status` (`status`),
    KEY               `idx_customer_level` (`customer_level`),
    KEY               `idx_customer_last_order_time` (`last_order_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='customers';

CREATE TABLE `inventory`
(
    `id`            bigint   NOT NULL AUTO_INCREMENT,
    `product_id`    bigint   NOT NULL,
    `warehouse_id`  bigint   NOT NULL,
    `location_id`   bigint            DEFAULT NULL,
    `stock_num`     int      NOT NULL DEFAULT 0,
    `locked_num`    int      NOT NULL DEFAULT 0,
    `available_num` int GENERATED ALWAYS AS ((coalesce(`stock_num`, 0) - coalesce(`locked_num`, 0))) STORED,
    `create_time`   datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_time`   datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_inventory_product_warehouse_location` (`product_id`,`warehouse_id`,`location_id`),
    UNIQUE KEY `uk_inventory_single_product_per_location` (`location_id`),
    KEY             `idx_inventory_warehouse` (`warehouse_id`),
    KEY             `idx_inventory_stock` (`stock_num`),
    CONSTRAINT `fk_inventory_product` FOREIGN KEY (`product_id`) REFERENCES `product` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `fk_inventory_warehouse` FOREIGN KEY (`warehouse_id`) REFERENCES `warehouse` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `fk_inventory_location` FOREIGN KEY (`location_id`) REFERENCES `location` (`id`) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='real time inventory';

CREATE TABLE `inventory_flow`
(
    `id`           bigint      NOT NULL AUTO_INCREMENT,
    `biz_type`     varchar(30) NOT NULL,
    `biz_id`       bigint      NOT NULL,
    `biz_item_id`  bigint               DEFAULT NULL,
    `source_no`    varchar(64)          DEFAULT NULL,
    `product_id`   bigint      NOT NULL,
    `warehouse_id` bigint      NOT NULL,
    `location_id`  bigint               DEFAULT NULL,
    `change_num`   int         NOT NULL,
    `before_stock` int         NOT NULL DEFAULT 0,
    `after_stock`  int         NOT NULL DEFAULT 0,
    `operator_id`  bigint               DEFAULT NULL,
    `remark`       varchar(255)         DEFAULT NULL,
    `create_time`  datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY            `idx_inventory_flow_biz` (`biz_type`,`biz_id`),
    KEY            `idx_inventory_flow_product` (`product_id`),
    KEY            `idx_inventory_flow_warehouse` (`warehouse_id`),
    KEY            `idx_inventory_flow_location` (`location_id`),
    KEY            `idx_inventory_flow_operator` (`operator_id`),
    KEY            `idx_inventory_flow_time` (`create_time`),
    CONSTRAINT `fk_inventory_flow_product` FOREIGN KEY (`product_id`) REFERENCES `product` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `fk_inventory_flow_warehouse` FOREIGN KEY (`warehouse_id`) REFERENCES `warehouse` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `fk_inventory_flow_location` FOREIGN KEY (`location_id`) REFERENCES `location` (`id`) ON DELETE SET NULL ON UPDATE RESTRICT,
    CONSTRAINT `fk_inventory_flow_operator` FOREIGN KEY (`operator_id`) REFERENCES `user` (`id`) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='inventory flow logs';

CREATE TABLE `purchase_order`
(
    `id`                    bigint         NOT NULL AUTO_INCREMENT,
    `order_no`              varchar(50)    NOT NULL,
    `supplier_id`           bigint         NOT NULL,
    `warehouse_id`          bigint         NOT NULL,
    `order_date`            datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `expected_arrival_date` datetime                DEFAULT NULL,
    `total_amount`          decimal(12, 2) NOT NULL DEFAULT 0.00,
    `status`                varchar(20)    NOT NULL DEFAULT 'PENDING',
    `in_status`             varchar(20)    NOT NULL DEFAULT 'NOT_IN',
    `apply_in_status`       varchar(20)    NOT NULL DEFAULT 'NOT_APPLIED',
    `apply_in_time`         datetime                DEFAULT NULL,
    `apply_in_user`         bigint                  DEFAULT NULL,
    `remark`                varchar(255)            DEFAULT NULL,
    `create_user`           bigint         NOT NULL,
    `audit_user`            bigint                  DEFAULT NULL,
    `audit_time`            datetime                DEFAULT NULL,
    `audit_remark`          varchar(255)            DEFAULT NULL,
    `create_time`           datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_user`           bigint                  DEFAULT NULL,
    `update_time`           datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `is_deleted`            tinyint        NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_purchase_order_no` (`order_no`),
    KEY                     `idx_purchase_supplier` (`supplier_id`),
    KEY                     `idx_purchase_warehouse` (`warehouse_id`),
    KEY                     `idx_purchase_status` (`status`),
    KEY                     `idx_purchase_in_status` (`in_status`),
    KEY                     `idx_purchase_apply_in_status` (`apply_in_status`),
    KEY                     `idx_purchase_create_time` (`create_time`),
    CONSTRAINT `fk_purchase_supplier` FOREIGN KEY (`supplier_id`) REFERENCES `supplier` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `fk_purchase_warehouse` FOREIGN KEY (`warehouse_id`) REFERENCES `warehouse` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `fk_purchase_create_user` FOREIGN KEY (`create_user`) REFERENCES `user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `fk_purchase_audit_user` FOREIGN KEY (`audit_user`) REFERENCES `user` (`id`) ON DELETE SET NULL ON UPDATE RESTRICT,
    CONSTRAINT `fk_purchase_update_user` FOREIGN KEY (`update_user`) REFERENCES `user` (`id`) ON DELETE SET NULL ON UPDATE RESTRICT,
    CONSTRAINT `fk_purchase_apply_in_user` FOREIGN KEY (`apply_in_user`) REFERENCES `user` (`id`) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='purchase orders';

CREATE TABLE `purchase_order_item`
(
    `id`           bigint         NOT NULL AUTO_INCREMENT,
    `order_id`     bigint         NOT NULL,
    `product_id`   bigint         NOT NULL,
    `product_name` varchar(100)   NOT NULL,
    `sku_code`     varchar(50)             DEFAULT NULL,
    `spec`         varchar(100)            DEFAULT NULL,
    `unit`         varchar(20)             DEFAULT NULL,
    `quantity`     int            NOT NULL,
    `unit_price`   decimal(10, 2) NOT NULL,
    `subtotal`     decimal(12, 2) NOT NULL,
    `received_qty` int            NOT NULL DEFAULT 0,
    `sort_no`      int            NOT NULL DEFAULT 0,
    `create_time`  datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_time`  datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `is_deleted`   tinyint        NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY            `idx_purchase_item_order` (`order_id`),
    KEY            `idx_purchase_item_product` (`product_id`),
    CONSTRAINT `fk_purchase_item_order` FOREIGN KEY (`order_id`) REFERENCES `purchase_order` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT,
    CONSTRAINT `fk_purchase_item_product` FOREIGN KEY (`product_id`) REFERENCES `product` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='purchase order items';

CREATE TABLE `sales_order`
(
    `id`               bigint         NOT NULL AUTO_INCREMENT,
    `order_no`         varchar(50)    NOT NULL,
    `customer_id`      bigint         NOT NULL,
    `warehouse_id`     bigint         NOT NULL,
    `order_date`       datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `total_amount`     decimal(12, 2) NOT NULL DEFAULT 0.00,
    `status`           varchar(20)    NOT NULL DEFAULT 'PENDING',
    `out_status`       varchar(20)    NOT NULL DEFAULT 'NOT_OUT',
    `apply_out_status` varchar(20)    NOT NULL DEFAULT 'NOT_APPLIED',
    `apply_out_time`   datetime                DEFAULT NULL,
    `apply_out_user`   bigint                  DEFAULT NULL,
    `remark`           varchar(255)            DEFAULT NULL,
    `create_user`      bigint         NOT NULL,
    `audit_user`       bigint                  DEFAULT NULL,
    `audit_time`       datetime                DEFAULT NULL,
    `audit_remark`     varchar(255)            DEFAULT NULL,
    `create_time`      datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_user`      bigint                  DEFAULT NULL,
    `update_time`      datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `is_deleted`       tinyint        NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sales_order_no` (`order_no`),
    KEY                `idx_sales_customer` (`customer_id`),
    KEY                `idx_sales_warehouse` (`warehouse_id`),
    KEY                `idx_sales_status` (`status`),
    KEY                `idx_sales_out_status` (`out_status`),
    KEY                `idx_sales_apply_out_status` (`apply_out_status`),
    KEY                `idx_sales_create_time` (`create_time`),
    CONSTRAINT `fk_sales_customer` FOREIGN KEY (`customer_id`) REFERENCES `customer` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `fk_sales_warehouse` FOREIGN KEY (`warehouse_id`) REFERENCES `warehouse` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `fk_sales_create_user` FOREIGN KEY (`create_user`) REFERENCES `user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `fk_sales_audit_user` FOREIGN KEY (`audit_user`) REFERENCES `user` (`id`) ON DELETE SET NULL ON UPDATE RESTRICT,
    CONSTRAINT `fk_sales_update_user` FOREIGN KEY (`update_user`) REFERENCES `user` (`id`) ON DELETE SET NULL ON UPDATE RESTRICT,
    CONSTRAINT `fk_sales_apply_out_user` FOREIGN KEY (`apply_out_user`) REFERENCES `user` (`id`) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='sales orders';

CREATE TABLE `sales_order_item`
(
    `id`           bigint         NOT NULL AUTO_INCREMENT,
    `order_id`     bigint         NOT NULL,
    `product_id`   bigint         NOT NULL,
    `product_name` varchar(100)   NOT NULL,
    `sku_code`     varchar(50)             DEFAULT NULL,
    `spec`         varchar(100)            DEFAULT NULL,
    `unit`         varchar(20)             DEFAULT NULL,
    `quantity`     int            NOT NULL,
    `unit_price`   decimal(10, 2) NOT NULL,
    `subtotal`     decimal(12, 2) NOT NULL,
    `shipped_qty`  int            NOT NULL DEFAULT 0,
    `sort_no`      int            NOT NULL DEFAULT 0,
    `create_time`  datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_time`  datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `is_deleted`   tinyint        NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY            `idx_sales_item_order` (`order_id`),
    KEY            `idx_sales_item_product` (`product_id`),
    CONSTRAINT `fk_sales_item_order` FOREIGN KEY (`order_id`) REFERENCES `sales_order` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT,
    CONSTRAINT `fk_sales_item_product` FOREIGN KEY (`product_id`) REFERENCES `product` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='sales order items';

CREATE TABLE `stock_in`
(
    `id`           bigint      NOT NULL AUTO_INCREMENT,
    `in_no`        varchar(50) NOT NULL,
    `source_type`  varchar(20) NOT NULL DEFAULT 'OTHER',
    `source_id`    bigint               DEFAULT NULL,
    `source_no`    varchar(50)          DEFAULT NULL,
    `warehouse_id` bigint      NOT NULL,
    `supplier_id`  bigint               DEFAULT NULL,
    `supplier`     varchar(100)         DEFAULT NULL,
    `total_num`    int         NOT NULL DEFAULT 0,
    `status`       varchar(20) NOT NULL DEFAULT 'NEW',
    `remark`       varchar(255)         DEFAULT NULL,
    `create_user`  bigint      NOT NULL,
    `approve_user` bigint               DEFAULT NULL,
    `approve_time` datetime             DEFAULT NULL,
    `create_time`  datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_time`  datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_stock_in_no` (`in_no`),
    UNIQUE KEY `uk_stock_in_purchase_source` (`source_type`,`source_id`),
    KEY            `idx_stock_in_status` (`status`),
    KEY            `idx_stock_in_warehouse` (`warehouse_id`),
    KEY            `idx_stock_in_supplier` (`supplier_id`),
    KEY            `idx_stock_in_create_time` (`create_time`),
    CONSTRAINT `fk_stock_in_warehouse` FOREIGN KEY (`warehouse_id`) REFERENCES `warehouse` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `fk_stock_in_supplier` FOREIGN KEY (`supplier_id`) REFERENCES `supplier` (`id`) ON DELETE SET NULL ON UPDATE RESTRICT,
    CONSTRAINT `fk_stock_in_create_user` FOREIGN KEY (`create_user`) REFERENCES `user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `fk_stock_in_approve_user` FOREIGN KEY (`approve_user`) REFERENCES `user` (`id`) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='stock in orders';

CREATE TABLE `stock_in_item`
(
    `id`             bigint       NOT NULL AUTO_INCREMENT,
    `stock_in_id`    bigint       NOT NULL,
    `source_item_id` bigint       DEFAULT NULL,
    `product_id`     bigint       NOT NULL,
    `product_name`   varchar(100) NOT NULL,
    `sku_code`       varchar(50)  DEFAULT NULL,
    `spec`           varchar(100) DEFAULT NULL,
    `unit`           varchar(20)  DEFAULT NULL,
    `quantity`       int          NOT NULL,
    `location_id`    bigint       DEFAULT NULL,
    PRIMARY KEY (`id`),
    KEY              `idx_stock_in_item_order` (`stock_in_id`),
    KEY              `idx_stock_in_item_product` (`product_id`),
    KEY              `idx_stock_in_item_location` (`location_id`),
    CONSTRAINT `fk_stock_in_item_order` FOREIGN KEY (`stock_in_id`) REFERENCES `stock_in` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT,
    CONSTRAINT `fk_stock_in_item_product` FOREIGN KEY (`product_id`) REFERENCES `product` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `fk_stock_in_item_location` FOREIGN KEY (`location_id`) REFERENCES `location` (`id`) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='stock in items';

CREATE TABLE `stock_in_approval`
(
    `id`               bigint      NOT NULL AUTO_INCREMENT,
    `stock_in_id`      bigint      NOT NULL,
    `approver_id`      bigint      NOT NULL,
    `approval_status`  varchar(20) NOT NULL,
    `approval_time`    datetime             DEFAULT NULL,
    `approval_comment` varchar(255)         DEFAULT NULL,
    `create_time`      datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY                `idx_stock_in_approval_order` (`stock_in_id`),
    CONSTRAINT `fk_stock_in_approval_order` FOREIGN KEY (`stock_in_id`) REFERENCES `stock_in` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT,
    CONSTRAINT `fk_stock_in_approval_user` FOREIGN KEY (`approver_id`) REFERENCES `user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='stock in approvals';

CREATE TABLE `stock_out`
(
    `id`           bigint      NOT NULL AUTO_INCREMENT,
    `out_no`       varchar(50) NOT NULL,
    `source_type`  varchar(20) NOT NULL DEFAULT 'OTHER',
    `source_id`    bigint               DEFAULT NULL,
    `source_no`    varchar(50)          DEFAULT NULL,
    `warehouse_id` bigint      NOT NULL,
    `customer_id`  bigint               DEFAULT NULL,
    `customer`     varchar(100)         DEFAULT NULL,
    `total_num`    int         NOT NULL DEFAULT 0,
    `status`       varchar(20) NOT NULL DEFAULT 'NEW',
    `remark`       varchar(255)         DEFAULT NULL,
    `create_user`  bigint      NOT NULL,
    `approve_user` bigint               DEFAULT NULL,
    `approve_time` datetime             DEFAULT NULL,
    `create_time`  datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_time`  datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_stock_out_no` (`out_no`),
    UNIQUE KEY `uk_stock_out_sales_source` (`source_type`,`source_id`),
    KEY            `idx_stock_out_status` (`status`),
    KEY            `idx_stock_out_warehouse` (`warehouse_id`),
    KEY            `idx_stock_out_customer` (`customer_id`),
    KEY            `idx_stock_out_create_time` (`create_time`),
    CONSTRAINT `fk_stock_out_warehouse` FOREIGN KEY (`warehouse_id`) REFERENCES `warehouse` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `fk_stock_out_customer` FOREIGN KEY (`customer_id`) REFERENCES `customer` (`id`) ON DELETE SET NULL ON UPDATE RESTRICT,
    CONSTRAINT `fk_stock_out_create_user` FOREIGN KEY (`create_user`) REFERENCES `user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `fk_stock_out_approve_user` FOREIGN KEY (`approve_user`) REFERENCES `user` (`id`) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='stock out orders';

CREATE TABLE `stock_out_item`
(
    `id`             bigint       NOT NULL AUTO_INCREMENT,
    `stock_out_id`   bigint       NOT NULL,
    `source_item_id` bigint       DEFAULT NULL,
    `product_id`     bigint       NOT NULL,
    `product_name`   varchar(100) NOT NULL,
    `sku_code`       varchar(50)  DEFAULT NULL,
    `spec`           varchar(100) DEFAULT NULL,
    `unit`           varchar(20)  DEFAULT NULL,
    `quantity`       int          NOT NULL,
    `location_id`    bigint       DEFAULT NULL,
    PRIMARY KEY (`id`),
    KEY              `idx_stock_out_item_order` (`stock_out_id`),
    KEY              `idx_stock_out_item_product` (`product_id`),
    KEY              `idx_stock_out_item_location` (`location_id`),
    CONSTRAINT `fk_stock_out_item_order` FOREIGN KEY (`stock_out_id`) REFERENCES `stock_out` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT,
    CONSTRAINT `fk_stock_out_item_product` FOREIGN KEY (`product_id`) REFERENCES `product` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `fk_stock_out_item_location` FOREIGN KEY (`location_id`) REFERENCES `location` (`id`) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='stock out items';

CREATE TABLE `stock_out_approval`
(
    `id`               bigint      NOT NULL AUTO_INCREMENT,
    `stock_out_id`     bigint      NOT NULL,
    `approver_id`      bigint      NOT NULL,
    `approval_status`  varchar(20) NOT NULL,
    `approval_time`    datetime             DEFAULT NULL,
    `approval_comment` varchar(255)         DEFAULT NULL,
    `create_time`      datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY                `idx_stock_out_approval_order` (`stock_out_id`),
    CONSTRAINT `fk_stock_out_approval_order` FOREIGN KEY (`stock_out_id`) REFERENCES `stock_out` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT,
    CONSTRAINT `fk_stock_out_approval_user` FOREIGN KEY (`approver_id`) REFERENCES `user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='stock out approvals';

CREATE TABLE `inventory_transfer`
(
    `id`            bigint      NOT NULL AUTO_INCREMENT,
    `transfer_no`   varchar(50) NOT NULL,
    `transfer_date` datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `status`        varchar(20) NOT NULL DEFAULT 'PENDING',
    `total_num`     int         NOT NULL DEFAULT 0,
    `remark`        varchar(255)         DEFAULT NULL,
    `create_user`   bigint      NOT NULL,
    `approve_user`  bigint               DEFAULT NULL,
    `approve_time`  datetime             DEFAULT NULL,
    `create_time`   datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_time`   datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_inventory_transfer_no` (`transfer_no`),
    KEY             `idx_inventory_transfer_status` (`status`),
    CONSTRAINT `fk_inventory_transfer_create_user` FOREIGN KEY (`create_user`) REFERENCES `user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `fk_inventory_transfer_approve_user` FOREIGN KEY (`approve_user`) REFERENCES `user` (`id`) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='inventory transfer orders';

CREATE TABLE `inventory_transfer_item`
(
    `id`                bigint NOT NULL AUTO_INCREMENT,
    `transfer_id`       bigint NOT NULL,
    `product_id`        bigint NOT NULL,
    `product_name`      varchar(100) DEFAULT NULL,
    `sku_code`          varchar(50)  DEFAULT NULL,
    `spec`              varchar(100) DEFAULT NULL,
    `unit`              varchar(20)  DEFAULT NULL,
    `quantity`          int    NOT NULL,
    `from_warehouse_id` bigint NOT NULL,
    `from_location_id`  bigint       DEFAULT NULL,
    `to_warehouse_id`   bigint NOT NULL,
    `to_location_id`    bigint       DEFAULT NULL,
    PRIMARY KEY (`id`),
    KEY                 `idx_transfer_item_order` (`transfer_id`),
    KEY                 `idx_transfer_item_product` (`product_id`),
    KEY                 `idx_transfer_item_from_location` (`from_location_id`),
    KEY                 `idx_transfer_item_to_location` (`to_location_id`),
    CONSTRAINT `fk_transfer_item_order` FOREIGN KEY (`transfer_id`) REFERENCES `inventory_transfer` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT,
    CONSTRAINT `fk_transfer_item_product` FOREIGN KEY (`product_id`) REFERENCES `product` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `fk_transfer_item_from_warehouse` FOREIGN KEY (`from_warehouse_id`) REFERENCES `warehouse` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `fk_transfer_item_from_location` FOREIGN KEY (`from_location_id`) REFERENCES `location` (`id`) ON DELETE SET NULL ON UPDATE RESTRICT,
    CONSTRAINT `fk_transfer_item_to_warehouse` FOREIGN KEY (`to_warehouse_id`) REFERENCES `warehouse` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `fk_transfer_item_to_location` FOREIGN KEY (`to_location_id`) REFERENCES `location` (`id`) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='inventory transfer items';

CREATE TABLE `stock_take`
(
    `id`           bigint      NOT NULL AUTO_INCREMENT,
    `take_no`      varchar(50) NOT NULL,
    `warehouse_id` bigint      NOT NULL,
    `status`       varchar(20) NOT NULL DEFAULT 'NEW',
    `remark`       varchar(255)         DEFAULT NULL,
    `create_user`  bigint      NOT NULL,
    `approve_user` bigint               DEFAULT NULL,
    `approve_time` datetime             DEFAULT NULL,
    `create_time`  datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_time`  datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_stock_take_no` (`take_no`),
    KEY            `idx_stock_take_warehouse` (`warehouse_id`),
    KEY            `idx_stock_take_status` (`status`),
    CONSTRAINT `fk_stock_take_warehouse` FOREIGN KEY (`warehouse_id`) REFERENCES `warehouse` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `fk_stock_take_create_user` FOREIGN KEY (`create_user`) REFERENCES `user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `fk_stock_take_approve_user` FOREIGN KEY (`approve_user`) REFERENCES `user` (`id`) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='stock take orders';

CREATE TABLE `stock_take_item`
(
    `id`            bigint NOT NULL AUTO_INCREMENT,
    `stock_take_id` bigint NOT NULL,
    `product_id`    bigint NOT NULL,
    `location_id`   bigint          DEFAULT NULL,
    `system_stock`  int    NOT NULL DEFAULT 0,
    `real_stock`    int    NOT NULL DEFAULT 0,
    `diff_num`      int    NOT NULL DEFAULT 0,
    `remark`        varchar(255)    DEFAULT NULL,
    PRIMARY KEY (`id`),
    KEY             `idx_stock_take_item_order` (`stock_take_id`),
    KEY             `idx_stock_take_item_product` (`product_id`),
    KEY             `idx_stock_take_item_location` (`location_id`),
    CONSTRAINT `fk_stock_take_item_order` FOREIGN KEY (`stock_take_id`) REFERENCES `stock_take` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT,
    CONSTRAINT `fk_stock_take_item_product` FOREIGN KEY (`product_id`) REFERENCES `product` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `fk_stock_take_item_location` FOREIGN KEY (`location_id`) REFERENCES `location` (`id`) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='stock take items';

CREATE TABLE `system_setting`
(
    `id`            bigint      NOT NULL AUTO_INCREMENT,
    `setting_key`   varchar(64) NOT NULL,
    `setting_value` varchar(500)         DEFAULT NULL,
    `description`   varchar(255)         DEFAULT NULL,
    `update_user`   bigint               DEFAULT NULL,
    `update_time`   datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_system_setting_key` (`setting_key`),
    CONSTRAINT `fk_system_setting_user` FOREIGN KEY (`update_user`) REFERENCES `user` (`id`) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='system settings';

CREATE TABLE `biz_notification`
(
    `id`             bigint       NOT NULL AUTO_INCREMENT,
    `message_type`   varchar(50)  NOT NULL,
    `title`          varchar(100) NOT NULL,
    `content`        varchar(500) NOT NULL,
    `business_type`  varchar(50)           DEFAULT NULL,
    `business_id`    bigint                DEFAULT NULL,
    `business_no`    varchar(64)           DEFAULT NULL,
    `target_role`    varchar(32)           DEFAULT NULL,
    `target_user_id` bigint                DEFAULT NULL,
    `route_path`     varchar(255)          DEFAULT NULL,
    `read_status`    tinyint      NOT NULL DEFAULT 0,
    `read_time`      datetime              DEFAULT NULL,
    `create_time`    datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY              `idx_biz_notification_role` (`target_role`),
    KEY              `idx_biz_notification_user` (`target_user_id`),
    KEY              `idx_biz_notification_read_status` (`read_status`),
    KEY              `idx_biz_notification_create_time` (`create_time`),
    CONSTRAINT `fk_biz_notification_user` FOREIGN KEY (`target_user_id`) REFERENCES `user` (`id`) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='persistent business notifications';

INSERT INTO `system_setting` (`setting_key`, `setting_value`, `description`)
VALUES ('WMS_ALLOW_MIXED_LOCATION', '0', '0 means one location stores only one product'),
       ('WMS_DEFAULT_SUPPLIER_LEVEL', 'C', 'default supplier level'),
       ('WMS_DEFAULT_CUSTOMER_LEVEL', 'C', 'default customer level') ON DUPLICATE KEY
UPDATE
    `setting_value` =
VALUES (`setting_value`), `description` =
VALUES (`description`);

SET
FOREIGN_KEY_CHECKS = 1;
