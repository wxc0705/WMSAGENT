-- Database-backed RBAC for the storemanagement schema.
-- This script uses the RBAC table names already present in storemanagement.sql:
--   sys_role(id, role_name)
--   sys_permission(id, perm_code)
--   sys_role_perm(role_id, perm_id)
--   sys_user_role(user_id, role_id)
-- It only adds the columns/indexes needed by the current backend.

CREATE TABLE IF NOT EXISTS sys_role (
    id BIGINT NOT NULL AUTO_INCREMENT,
    role_name VARCHAR(50) NULL DEFAULT NULL,
    PRIMARY KEY (id) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci ROW_FORMAT=DYNAMIC;

CREATE TABLE IF NOT EXISTS sys_permission (
    id BIGINT NOT NULL AUTO_INCREMENT,
    perm_code VARCHAR(100) NULL DEFAULT NULL,
    PRIMARY KEY (id) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci ROW_FORMAT=DYNAMIC;

CREATE TABLE IF NOT EXISTS sys_role_perm (
    role_id BIGINT NULL DEFAULT NULL,
    perm_id BIGINT NULL DEFAULT NULL,
    INDEX idx_role_id (role_id) USING BTREE,
    INDEX idx_perm_id (perm_id) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci ROW_FORMAT=DYNAMIC;

CREATE TABLE IF NOT EXISTS sys_user_role (
    user_id BIGINT NULL DEFAULT NULL,
    role_id BIGINT NULL DEFAULT NULL,
    INDEX idx_user_id (user_id) USING BTREE,
    INDEX idx_role_id (role_id) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci ROW_FORMAT=DYNAMIC;

-- Ensure sys_role has the fields required by the backend.
SET @has_sys_role_role_label := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_role' AND COLUMN_NAME = 'role_label'
);
SET @sql := IF(@has_sys_role_role_label = 0,
    'ALTER TABLE sys_role ADD COLUMN role_label VARCHAR(64) NOT NULL DEFAULT '''' AFTER role_name',
    'SELECT 1'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

ALTER TABLE sys_role
    MODIFY COLUMN role_name VARCHAR(50)
    CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL;

SET @has_sys_role_status := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_role' AND COLUMN_NAME = 'status'
);
SET @sql := IF(@has_sys_role_status = 0,
    'ALTER TABLE sys_role ADD COLUMN status TINYINT NOT NULL DEFAULT 1 AFTER role_label',
    'SELECT 1'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @has_sys_role_remark := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_role' AND COLUMN_NAME = 'remark'
);
SET @sql := IF(@has_sys_role_remark = 0,
    'ALTER TABLE sys_role ADD COLUMN remark VARCHAR(255) NULL AFTER status',
    'SELECT 1'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @has_sys_role_create_time := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_role' AND COLUMN_NAME = 'create_time'
);
SET @sql := IF(@has_sys_role_create_time = 0,
    'ALTER TABLE sys_role ADD COLUMN create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP AFTER remark',
    'SELECT 1'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @has_sys_role_update_time := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_role' AND COLUMN_NAME = 'update_time'
);
SET @sql := IF(@has_sys_role_update_time = 0,
    'ALTER TABLE sys_role ADD COLUMN update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP AFTER create_time',
    'SELECT 1'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

UPDATE sys_role
SET role_name = CASE UPPER(TRIM(role_name))
    WHEN 'ADMIN' THEN 'Administrator'
    WHEN 'ADMINISTRATOR' THEN 'Administrator'
    WHEN 'MANAGER' THEN 'Administrator'
    WHEN 'SYSTEM_ADMIN' THEN 'Administrator'
    WHEN 'SYSTEM ADMIN' THEN 'Administrator'
    WHEN 'WORKER' THEN 'Warehouse Staff'
    WHEN 'WAREHOUSE' THEN 'Warehouse Staff'
    WHEN 'WAREHOUSE_STAFF' THEN 'Warehouse Staff'
    WHEN 'WAREHOUSE STAFF' THEN 'Warehouse Staff'
    WHEN 'PURCHASING' THEN 'Purchasing Staff'
    WHEN 'PURCHASING_STAFF' THEN 'Purchasing Staff'
    WHEN 'PURCHASING STAFF' THEN 'Purchasing Staff'
    WHEN 'SALES' THEN 'Sales Staff'
    WHEN 'SALES_STAFF' THEN 'Sales Staff'
    WHEN 'SALES STAFF' THEN 'Sales Staff'
    ELSE role_name
END
WHERE role_name IS NOT NULL AND TRIM(role_name) <> '';

DELETE r1
FROM sys_role r1
JOIN sys_role r2
  ON r1.role_name COLLATE utf8mb4_0900_ai_ci = r2.role_name COLLATE utf8mb4_0900_ai_ci
 AND r1.id > r2.id
WHERE r1.role_name IS NOT NULL
  AND TRIM(r1.role_name) <> '';

SET @has_sys_role_name_uk := (
    SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_role' AND INDEX_NAME = 'uk_sys_role_name'
);
SET @sql := IF(@has_sys_role_name_uk = 0,
    'ALTER TABLE sys_role ADD UNIQUE KEY uk_sys_role_name (role_name)',
    'SELECT 1'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Ensure sys_permission has page/action metadata. storemanagement.sql uses perm_code.
SET @has_sys_permission_perm_code := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_permission' AND COLUMN_NAME = 'perm_code'
);
SET @sql := IF(@has_sys_permission_perm_code = 0,
    'ALTER TABLE sys_permission ADD COLUMN perm_code VARCHAR(100) NULL AFTER id',
    'SELECT 1'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @has_sys_permission_name := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_permission' AND COLUMN_NAME = 'permission_name'
);
SET @sql := IF(@has_sys_permission_name = 0,
    'ALTER TABLE sys_permission ADD COLUMN permission_name VARCHAR(128) NOT NULL DEFAULT '''' AFTER perm_code',
    'SELECT 1'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @has_sys_permission_page := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_permission' AND COLUMN_NAME = 'page'
);
SET @sql := IF(@has_sys_permission_page = 0,
    'ALTER TABLE sys_permission ADD COLUMN page VARCHAR(64) NOT NULL DEFAULT '''' AFTER permission_name',
    'SELECT 1'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @has_sys_permission_action := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_permission' AND COLUMN_NAME = 'action'
);
SET @sql := IF(@has_sys_permission_action = 0,
    'ALTER TABLE sys_permission ADD COLUMN action VARCHAR(32) NOT NULL DEFAULT '''' AFTER page',
    'SELECT 1'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @has_sys_permission_status := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_permission' AND COLUMN_NAME = 'status'
);
SET @sql := IF(@has_sys_permission_status = 0,
    'ALTER TABLE sys_permission ADD COLUMN status TINYINT NOT NULL DEFAULT 1 AFTER action',
    'SELECT 1'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @has_sys_permission_create_time := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_permission' AND COLUMN_NAME = 'create_time'
);
SET @sql := IF(@has_sys_permission_create_time = 0,
    'ALTER TABLE sys_permission ADD COLUMN create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP AFTER status',
    'SELECT 1'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @has_sys_permission_update_time := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_permission' AND COLUMN_NAME = 'update_time'
);
SET @sql := IF(@has_sys_permission_update_time = 0,
    'ALTER TABLE sys_permission ADD COLUMN update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP AFTER create_time',
    'SELECT 1'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

DELETE p1
FROM sys_permission p1
JOIN sys_permission p2
  ON p1.perm_code = p2.perm_code
 AND p1.id > p2.id
WHERE p1.perm_code IS NOT NULL
  AND TRIM(p1.perm_code) <> '';

SET @has_sys_permission_perm_code_uk := (
    SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_permission' AND INDEX_NAME = 'uk_sys_permission_perm_code'
);
SET @sql := IF(@has_sys_permission_perm_code_uk = 0,
    'ALTER TABLE sys_permission ADD UNIQUE KEY uk_sys_permission_perm_code (perm_code)',
    'SELECT 1'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @has_sys_permission_page_action_uk := (
    SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_permission' AND INDEX_NAME = 'uk_sys_permission_page_action'
);
SET @sql := IF(@has_sys_permission_page_action_uk = 0,
    'ALTER TABLE sys_permission ADD UNIQUE KEY uk_sys_permission_page_action (page, action)',
    'SELECT 1'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Ensure sys_role_perm can store unique role-permission bindings.
SET @has_sys_role_perm_id := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_role_perm' AND COLUMN_NAME = 'id'
);
SET @sql := IF(@has_sys_role_perm_id = 0,
    'ALTER TABLE sys_role_perm ADD COLUMN id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY FIRST',
    'SELECT 1'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @has_sys_role_perm_create_time := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_role_perm' AND COLUMN_NAME = 'create_time'
);
SET @sql := IF(@has_sys_role_perm_create_time = 0,
    'ALTER TABLE sys_role_perm ADD COLUMN create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP',
    'SELECT 1'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

DELETE rp1
FROM sys_role_perm rp1
JOIN sys_role_perm rp2
  ON rp1.role_id = rp2.role_id
 AND rp1.perm_id = rp2.perm_id
 AND rp1.id > rp2.id
WHERE rp1.role_id IS NOT NULL
  AND rp1.perm_id IS NOT NULL;

SET @has_sys_role_perm_uk := (
    SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_role_perm' AND INDEX_NAME = 'uk_sys_role_perm'
);
SET @sql := IF(@has_sys_role_perm_uk = 0,
    'ALTER TABLE sys_role_perm ADD UNIQUE KEY uk_sys_role_perm (role_id, perm_id)',
    'SELECT 1'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Ensure sys_user_role can store unique user-role bindings.
SET @has_sys_user_role_id := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user_role' AND COLUMN_NAME = 'id'
);
SET @sql := IF(@has_sys_user_role_id = 0,
    'ALTER TABLE sys_user_role ADD COLUMN id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY FIRST',
    'SELECT 1'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @has_sys_user_role_create_time := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user_role' AND COLUMN_NAME = 'create_time'
);
SET @sql := IF(@has_sys_user_role_create_time = 0,
    'ALTER TABLE sys_user_role ADD COLUMN create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP',
    'SELECT 1'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

DELETE ur1
FROM sys_user_role ur1
JOIN sys_user_role ur2
  ON ur1.user_id = ur2.user_id
 AND ur1.role_id = ur2.role_id
 AND ur1.id > ur2.id
WHERE ur1.user_id IS NOT NULL
  AND ur1.role_id IS NOT NULL;

SET @has_sys_user_role_uk := (
    SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user_role' AND INDEX_NAME = 'uk_sys_user_role'
);
SET @sql := IF(@has_sys_user_role_uk = 0,
    'ALTER TABLE sys_user_role ADD UNIQUE KEY uk_sys_user_role (user_id, role_id)',
    'SELECT 1'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Add session invalidation version to the business user table from storemanagement.sql.
SET @has_auth_version := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user' AND COLUMN_NAME = 'auth_version'
);
SET @sql := IF(@has_auth_version = 0,
    'ALTER TABLE `user` ADD COLUMN auth_version INT NOT NULL DEFAULT 0 COMMENT ''Permission/session version'' AFTER status',
    'SELECT 1'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Seed roles.
INSERT INTO sys_role (role_name, role_label, status, remark)
VALUES
    ('Administrator', 'System Administrator', 1, 'Full system access'),
    ('Warehouse Staff', 'Warehouse Staff', 1, 'Warehouse, inventory, stock-in and stock-out operations'),
    ('Purchasing Staff', 'Purchasing Staff', 1, 'Supplier and purchase operations'),
    ('Sales Staff', 'Sales Staff', 1, 'Customer and sales operations')
ON DUPLICATE KEY UPDATE
    role_label = VALUES(role_label),
    status = VALUES(status),
    remark = VALUES(remark),
    update_time = NOW();

-- Seed permissions using storemanagement.sql's perm_code column.
INSERT INTO sys_permission (perm_code, permission_name, page, action, status)
VALUES
    ('dashboard:view', 'Dashboard View', 'dashboard', 'view', 1),
    ('chatAI:view', 'AI Chat View', 'chatAI', 'view', 1),
    ('chatAI:upload', 'Knowledge Document Upload', 'chatAI', 'upload', 1),
    ('agentTrace:view', 'Agent Trace View', 'agentTrace', 'view', 1),
    ('supplier:view', 'Supplier View', 'supplier', 'view', 1),
    ('supplier:add', 'Supplier Add', 'supplier', 'add', 1),
    ('supplier:edit', 'Supplier Edit', 'supplier', 'edit', 1),
    ('supplier:delete', 'Supplier Delete', 'supplier', 'delete', 1),
    ('customer:view', 'Customer View', 'customer', 'view', 1),
    ('customer:add', 'Customer Add', 'customer', 'add', 1),
    ('customer:edit', 'Customer Edit', 'customer', 'edit', 1),
    ('customer:delete', 'Customer Delete', 'customer', 'delete', 1),
    ('product:view', 'Product View', 'product', 'view', 1),
    ('product:add', 'Product Add', 'product', 'add', 1),
    ('product:edit', 'Product Edit', 'product', 'edit', 1),
    ('product:delete', 'Product Delete', 'product', 'delete', 1),
    ('warehouse:view', 'Warehouse View', 'warehouse', 'view', 1),
    ('warehouse:add', 'Warehouse Add', 'warehouse', 'add', 1),
    ('warehouse:edit', 'Warehouse Edit', 'warehouse', 'edit', 1),
    ('warehouse:delete', 'Warehouse Delete', 'warehouse', 'delete', 1),
    ('location:view', 'Location View', 'location', 'view', 1),
    ('location:add', 'Location Add', 'location', 'add', 1),
    ('location:edit', 'Location Edit', 'location', 'edit', 1),
    ('location:delete', 'Location Delete', 'location', 'delete', 1),
    ('purchase:view', 'Purchase View', 'purchase', 'view', 1),
    ('purchase:add', 'Purchase Add', 'purchase', 'add', 1),
    ('purchase:edit', 'Purchase Edit', 'purchase', 'edit', 1),
    ('purchase:delete', 'Purchase Delete', 'purchase', 'delete', 1),
    ('purchase:approve', 'Purchase Approve', 'purchase', 'approve', 1),
    ('sales:view', 'Sales View', 'sales', 'view', 1),
    ('sales:add', 'Sales Add', 'sales', 'add', 1),
    ('sales:edit', 'Sales Edit', 'sales', 'edit', 1),
    ('sales:delete', 'Sales Delete', 'sales', 'delete', 1),
    ('sales:approve', 'Sales Approve', 'sales', 'approve', 1),
    ('inventoryTransfer:view', 'Inventory Transfer View', 'inventoryTransfer', 'view', 1),
    ('inventoryTransfer:add', 'Inventory Transfer Add', 'inventoryTransfer', 'add', 1),
    ('inventoryTransfer:edit', 'Inventory Transfer Edit', 'inventoryTransfer', 'edit', 1),
    ('inventoryTransfer:delete', 'Inventory Transfer Delete', 'inventoryTransfer', 'delete', 1),
    ('inventory:view', 'Inventory View', 'inventory', 'view', 1),
    ('inventory:add', 'Inventory Add', 'inventory', 'add', 1),
    ('inventory:edit', 'Inventory Edit', 'inventory', 'edit', 1),
    ('inventory:delete', 'Inventory Delete', 'inventory', 'delete', 1),
    ('inventoryCheck:view', 'Stock Take View', 'inventoryCheck', 'view', 1),
    ('inventoryCheck:add', 'Stock Take Add', 'inventoryCheck', 'add', 1),
    ('inventoryCheck:edit', 'Stock Take Edit', 'inventoryCheck', 'edit', 1),
    ('inventoryCheck:delete', 'Stock Take Delete', 'inventoryCheck', 'delete', 1),
    ('stockInApproval:view', 'Stock In View', 'stockInApproval', 'view', 1),
    ('stockInApproval:add', 'Stock In Add', 'stockInApproval', 'add', 1),
    ('stockInApproval:approve', 'Stock In Approve', 'stockInApproval', 'approve', 1),
    ('stockOutApproval:view', 'Stock Out View', 'stockOutApproval', 'view', 1),
    ('stockOutApproval:add', 'Stock Out Add', 'stockOutApproval', 'add', 1),
    ('stockOutApproval:approve', 'Stock Out Approve', 'stockOutApproval', 'approve', 1),
    ('system:view', 'System User View', 'system', 'view', 1),
    ('system:add', 'System User Add', 'system', 'add', 1),
    ('system:edit', 'System User Edit', 'system', 'edit', 1),
    ('system:delete', 'System User Delete', 'system', 'delete', 1),
    ('reports:view', 'Reports View', 'reports', 'view', 1)
ON DUPLICATE KEY UPDATE
    perm_code = VALUES(perm_code),
    permission_name = VALUES(permission_name),
    page = VALUES(page),
    action = VALUES(action),
    status = VALUES(status),
    update_time = NOW();

-- Seed role permissions into the existing sys_role_perm table.
INSERT IGNORE INTO sys_role_perm (role_id, perm_id, create_time)
SELECT r.id, p.id, NOW()
FROM sys_role r
JOIN sys_permission p
WHERE r.role_name = 'Administrator';

INSERT IGNORE INTO sys_role_perm (role_id, perm_id, create_time)
SELECT r.id, p.id, NOW()
FROM sys_role r
JOIN sys_permission p ON p.perm_code IN (
    'dashboard:view', 'chatAI:view',
    'product:view',
    'warehouse:view', 'warehouse:add', 'warehouse:edit', 'warehouse:delete',
    'location:view', 'location:add', 'location:edit', 'location:delete',
    'inventoryTransfer:view', 'inventoryTransfer:add', 'inventoryTransfer:edit', 'inventoryTransfer:delete',
    'inventory:view', 'inventory:add', 'inventory:edit', 'inventory:delete',
    'inventoryCheck:view', 'inventoryCheck:add', 'inventoryCheck:edit', 'inventoryCheck:delete',
    'stockInApproval:view', 'stockInApproval:approve',
    'stockOutApproval:view', 'stockOutApproval:approve',
    'reports:view'
)
WHERE r.role_name = 'Warehouse Staff';

INSERT IGNORE INTO sys_role_perm (role_id, perm_id, create_time)
SELECT r.id, p.id, NOW()
FROM sys_role r
JOIN sys_permission p ON p.perm_code IN (
    'dashboard:view', 'chatAI:view',
    'supplier:view', 'supplier:add', 'supplier:edit',
    'product:view', 'warehouse:view', 'location:view',
    'purchase:view', 'purchase:add', 'purchase:edit', 'purchase:delete',
    'stockInApproval:view', 'stockInApproval:add',
    'reports:view'
)
WHERE r.role_name = 'Purchasing Staff';

INSERT IGNORE INTO sys_role_perm (role_id, perm_id, create_time)
SELECT r.id, p.id, NOW()
FROM sys_role r
JOIN sys_permission p ON p.perm_code IN (
    'dashboard:view', 'chatAI:view',
    'customer:view', 'customer:add', 'customer:edit',
    'product:view', 'warehouse:view', 'location:view',
    'sales:view', 'sales:add', 'sales:edit', 'sales:delete',
    'stockOutApproval:view', 'stockOutApproval:add',
    'reports:view'
)
WHERE r.role_name = 'Sales Staff';

-- Normalize storemanagement.sql user.role values before backfilling sys_user_role.
UPDATE `user`
SET role = CASE UPPER(TRIM(role))
    WHEN 'ADMIN' THEN 'Administrator'
    WHEN 'ADMINISTRATOR' THEN 'Administrator'
    WHEN 'MANAGER' THEN 'Administrator'
    WHEN 'SYSTEM_ADMIN' THEN 'Administrator'
    WHEN 'SYSTEM ADMIN' THEN 'Administrator'
    WHEN 'WORKER' THEN 'Warehouse Staff'
    WHEN 'WAREHOUSE' THEN 'Warehouse Staff'
    WHEN 'WAREHOUSE_STAFF' THEN 'Warehouse Staff'
    WHEN 'WAREHOUSE STAFF' THEN 'Warehouse Staff'
    WHEN 'PURCHASING' THEN 'Purchasing Staff'
    WHEN 'PURCHASING_STAFF' THEN 'Purchasing Staff'
    WHEN 'PURCHASING STAFF' THEN 'Purchasing Staff'
    WHEN 'SALES' THEN 'Sales Staff'
    WHEN 'SALES_STAFF' THEN 'Sales Staff'
    WHEN 'SALES STAFF' THEN 'Sales Staff'
    ELSE role
END
WHERE role IS NOT NULL AND TRIM(role) <> '';

DROP TRIGGER IF EXISTS trg_sys_user_role_ai_auth_version;
DROP TRIGGER IF EXISTS trg_sys_user_role_au_auth_version;
DROP TRIGGER IF EXISTS trg_sys_user_role_ad_auth_version;

-- Backfill existing business users before creating triggers. If triggers are already present,
-- the DROP statements above prevent MySQL 1442 when this INSERT reads from `user`.
INSERT IGNORE INTO sys_user_role (user_id, role_id, create_time)
SELECT u.id, r.id, NOW()
FROM `user` u
JOIN sys_role r ON r.role_name COLLATE utf8mb4_0900_ai_ci = u.role COLLATE utf8mb4_0900_ai_ci
WHERE u.role IS NOT NULL
  AND TRIM(u.role) <> '';

DELIMITER $$
CREATE TRIGGER trg_sys_user_role_ai_auth_version
AFTER INSERT ON sys_user_role
FOR EACH ROW
BEGIN
    UPDATE `user`
    SET auth_version = COALESCE(auth_version, 0) + 1,
        update_time = NOW()
    WHERE id = NEW.user_id;
END$$

CREATE TRIGGER trg_sys_user_role_au_auth_version
AFTER UPDATE ON sys_user_role
FOR EACH ROW
BEGIN
    IF NEW.role_id <> OLD.role_id THEN
        UPDATE `user`
        SET auth_version = COALESCE(auth_version, 0) + 1,
            update_time = NOW()
        WHERE id = NEW.user_id;
    END IF;
END$$

CREATE TRIGGER trg_sys_user_role_ad_auth_version
AFTER DELETE ON sys_user_role
FOR EACH ROW
BEGIN
    UPDATE `user`
    SET auth_version = COALESCE(auth_version, 0) + 1,
        update_time = NOW()
    WHERE id = OLD.user_id;
END$$
DELIMITER ;
