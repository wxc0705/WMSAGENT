SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS `biz_notification`
(
    `id`
    bigint
    NOT
    NULL
    AUTO_INCREMENT
    COMMENT
    '通知ID',
    `message_key`
    varchar
(
    150
) DEFAULT NULL COMMENT '幂等消息键',
    `biz_type` varchar
(
    30
) NOT NULL COMMENT '业务类型',
    `biz_id` bigint DEFAULT NULL COMMENT '业务单ID',
    `biz_no` varchar
(
    50
) DEFAULT NULL COMMENT '业务单号',
    `title` varchar
(
    100
) NOT NULL COMMENT '通知标题',
    `content` varchar
(
    500
) NOT NULL COMMENT '通知内容',
    `level` varchar
(
    20
) NOT NULL DEFAULT 'success' COMMENT '通知级别',
    `route` varchar
(
    100
) DEFAULT NULL COMMENT '前端跳转地址',
    `target_role` varchar
(
    30
) DEFAULT NULL COMMENT '目标角色',
    `target_user_id` bigint DEFAULT NULL COMMENT '目标用户',
    `is_read` tinyint NOT NULL DEFAULT 0 COMMENT '是否已读',
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `read_time` datetime DEFAULT NULL COMMENT '读取时间',
    PRIMARY KEY
(
    `id`
),
    UNIQUE KEY `uk_biz_notification_message_key`
(
    `message_key`
),
    KEY `idx_biz_notification_role`
(
    `target_role`
),
    KEY `idx_biz_notification_user`
(
    `target_user_id`
),
    KEY `idx_biz_notification_read_time`
(
    `is_read`,
    `create_time`
)
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE =utf8mb4_0900_ai_ci COMMENT='业务通知表';

DROP PROCEDURE IF EXISTS `add_biz_notification_column_if_missing`;
DELIMITER
//
CREATE PROCEDURE `add_biz_notification_column_if_missing`(
    IN p_column_name varchar (64),
    IN p_column_definition varchar (500)
)
BEGIN
  IF
NOT EXISTS (
    SELECT 1
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'biz_notification'
      AND column_name = p_column_name
  ) THEN
    SET @ddl = CONCAT('ALTER TABLE `biz_notification` ADD COLUMN ', p_column_definition);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
END IF;
END
//
DELIMITER ;

CALL `add_biz_notification_column_if_missing`('message_key', '`message_key` varchar(150) DEFAULT NULL COMMENT ''幂等消息键'' AFTER `id`');
CALL `add_biz_notification_column_if_missing`('biz_type', '`biz_type` varchar(30) NOT NULL DEFAULT ''SYSTEM'' COMMENT ''业务类型'' AFTER `message_key`');
CALL `add_biz_notification_column_if_missing`('biz_id', '`biz_id` bigint DEFAULT NULL COMMENT ''业务单ID'' AFTER `biz_type`');
CALL `add_biz_notification_column_if_missing`('biz_no', '`biz_no` varchar(50) DEFAULT NULL COMMENT ''业务单号'' AFTER `biz_id`');
CALL `add_biz_notification_column_if_missing`('title', '`title` varchar(100) NOT NULL DEFAULT ''业务通知'' COMMENT ''通知标题'' AFTER `biz_no`');
CALL `add_biz_notification_column_if_missing`('content', '`content` varchar(500) NOT NULL DEFAULT '''' COMMENT ''通知内容'' AFTER `title`');
CALL `add_biz_notification_column_if_missing`('level', '`level` varchar(20) NOT NULL DEFAULT ''success'' COMMENT ''通知级别'' AFTER `content`');
CALL `add_biz_notification_column_if_missing`('route', '`route` varchar(100) DEFAULT NULL COMMENT ''前端跳转地址'' AFTER `level`');
CALL `add_biz_notification_column_if_missing`('target_role', '`target_role` varchar(30) DEFAULT NULL COMMENT ''目标角色'' AFTER `route`');
CALL `add_biz_notification_column_if_missing`('target_user_id', '`target_user_id` bigint DEFAULT NULL COMMENT ''目标用户'' AFTER `target_role`');
CALL `add_biz_notification_column_if_missing`('is_read', '`is_read` tinyint NOT NULL DEFAULT 0 COMMENT ''是否已读'' AFTER `target_user_id`');
CALL `add_biz_notification_column_if_missing`('create_time', '`create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT ''创建时间'' AFTER `is_read`');
CALL `add_biz_notification_column_if_missing`('read_time', '`read_time` datetime DEFAULT NULL COMMENT ''读取时间'' AFTER `create_time`');

DROP PROCEDURE IF EXISTS `add_biz_notification_column_if_missing`;

SET
@idx_exists = (
  SELECT COUNT(1)
  FROM information_schema.statistics
  WHERE table_schema = DATABASE()
    AND table_name = 'biz_notification'
    AND index_name = 'uk_biz_notification_message_key'
);
SET
@idx_sql = IF(@idx_exists = 0,
  'ALTER TABLE `biz_notification` ADD UNIQUE KEY `uk_biz_notification_message_key` (`message_key`)',
  'SELECT 1'
);
PREPARE stmt FROM @idx_sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
