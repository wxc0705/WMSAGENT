-- Core WMS data integrity constraints.
-- This script is idempotent for MySQL: it can be executed repeatedly.

DELIMITER //

DROP PROCEDURE IF EXISTS add_unique_index_if_missing//

CREATE PROCEDURE add_unique_index_if_missing(
    IN p_table_name VARCHAR(64),
    IN p_index_name VARCHAR(64),
    IN p_column_name VARCHAR(64)
)
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM information_schema.statistics
        WHERE table_schema = DATABASE()
          AND table_name = p_table_name
          AND index_name = p_index_name
    ) THEN
        SET @ddl = CONCAT(
            'ALTER TABLE `', REPLACE(p_table_name, '`', '``'),
            '` ADD UNIQUE KEY `', REPLACE(p_index_name, '`', '``'),
            '` (`', REPLACE(p_column_name, '`', '``'), '`)'
        );
        PREPARE stmt FROM @ddl;
        EXECUTE stmt;
        DEALLOCATE PREPARE stmt;
    END IF;
END//

DELIMITER ;

CALL add_unique_index_if_missing('purchase_order', 'uk_purchase_order_no', 'order_no');
CALL add_unique_index_if_missing('sales_order', 'uk_sales_order_no', 'order_no');
CALL add_unique_index_if_missing('stock_in', 'uk_stock_in_no', 'in_no');
CALL add_unique_index_if_missing('stock_out', 'uk_stock_out_no', 'out_no');
CALL add_unique_index_if_missing('inventory_transfer', 'uk_inventory_transfer_no', 'transfer_no');
CALL add_unique_index_if_missing('stock_take', 'uk_stock_take_no', 'take_no');
CALL add_unique_index_if_missing('customer', 'uk_customer_code', 'customer_code');
CALL add_unique_index_if_missing('supplier', 'uk_supplier_code', 'supplier_code');
CALL add_unique_index_if_missing('warehouse', 'uk_warehouse_code', 'warehouse_code');
CALL add_unique_index_if_missing('location', 'uk_location_code', 'location_code');
CALL add_unique_index_if_missing('product', 'uk_product_sku_code', 'sku_code');

DROP PROCEDURE IF EXISTS add_unique_index_if_missing;

CREATE TABLE IF NOT EXISTS inventory_reservation (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    biz_type VARCHAR(32) NOT NULL,
    biz_id BIGINT NOT NULL,
    biz_item_id BIGINT NULL,
    inventory_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    warehouse_id BIGINT NOT NULL,
    location_id BIGINT NULL,
    quantity INT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'LOCKED',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_inventory_reservation_item (biz_type, biz_item_id, inventory_id),
    KEY idx_inventory_reservation_biz (biz_type, biz_id, status),
    KEY idx_inventory_reservation_inventory (inventory_id, status)
);
