CREATE TABLE IF NOT EXISTS `sys_dict_type` (
    `id`             INT          NOT NULL AUTO_INCREMENT COMMENT '主键',
    `dict_code`      VARCHAR(64)  NOT NULL COMMENT '字典类型编码',
    `dict_name`      VARCHAR(100) NOT NULL COMMENT '字典类型名称',
    `description`    VARCHAR(500) NULL COMMENT '字典类型说明',
    `built_in_flag`  VARCHAR(3)   NOT NULL DEFAULT 'NO' COMMENT '内置标记：YES=系统内置，NO=自定义',

    `create_by`      INT          NOT NULL COMMENT '创建人',
    `create_at`      DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `update_by`      INT          NOT NULL COMMENT '更新人',
    `update_at`      DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
                                     ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    `delete_at`      DATETIME(3)  NULL COMMENT '删除时间，未删除时为空',
    `delete_flag`    VARCHAR(2)   NULL DEFAULT 'NO' COMMENT '删除标记：NO=未删除，NULL=已删除',

    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_dict_type_code_delete` (`dict_code`, `delete_flag`)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COMMENT='系统字典类型';

CREATE TABLE IF NOT EXISTS `sys_dict_value` (
    `id`             INT          NOT NULL AUTO_INCREMENT COMMENT '主键',
    `dict_type_id`   INT          NOT NULL COMMENT '所属字典类型 ID',
    `dict_value`     VARCHAR(64)  NOT NULL COMMENT '字典值编码',
    `dict_label`     VARCHAR(100) NOT NULL COMMENT '字典值显示标签',
    `sort_order`     INT          NOT NULL DEFAULT 0 COMMENT '排序值，越小越靠前',
    `built_in_flag`  VARCHAR(3)   NOT NULL DEFAULT 'NO' COMMENT '内置标记：YES=系统内置，NO=自定义',

    `create_by`      INT          NOT NULL COMMENT '创建人',
    `create_at`      DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `update_by`      INT          NOT NULL COMMENT '更新人',
    `update_at`      DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
                                     ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    `delete_at`      DATETIME(3)  NULL COMMENT '删除时间，未删除时为空',
    `delete_flag`    VARCHAR(2)   NULL DEFAULT 'NO' COMMENT '删除标记：NO=未删除，NULL=已删除',

    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_dict_value_type_value_delete`
        (`dict_type_id`, `dict_value`, `delete_flag`),
    KEY `idx_sys_dict_value_type_sort` (`dict_type_id`, `delete_flag`, `sort_order`)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COMMENT='系统字典值';

ALTER TABLE `sys_dict_type`
    MODIFY COLUMN `built_in_flag` VARCHAR(3) NOT NULL DEFAULT 'NO'
        COMMENT '内置标记：YES=系统内置，NO=自定义';

ALTER TABLE `sys_dict_value`
    MODIFY COLUMN `built_in_flag` VARCHAR(3) NOT NULL DEFAULT 'NO'
        COMMENT '内置标记：YES=系统内置，NO=自定义';

INSERT INTO `sys_dict_type`
    (`dict_code`, `dict_name`, `description`, `built_in_flag`, `create_by`, `update_by`, `delete_flag`)
VALUES
    ('STATUS', '状态', '用户或菜单的启用状态', 'YES', 0, 0, 'NO'),
    ('USER_TYPE', '用户群体', 'Web 管理用户和移动端用户群体', 'YES', 0, 0, 'NO')
ON DUPLICATE KEY UPDATE `id` = `id`;

INSERT INTO `sys_dict_value`
    (`dict_type_id`, `dict_value`, `dict_label`, `sort_order`, `built_in_flag`, `create_by`, `update_by`, `delete_flag`)
SELECT dict_type.`id`, seed.dict_value, seed.dict_label, seed.sort_order, 'YES', 0, 0, 'NO'
FROM `sys_dict_type` AS dict_type
JOIN (
    SELECT 'STATUS' AS dict_code, 'ENABLED' AS dict_value, '启用' AS dict_label, 1 AS sort_order
    UNION ALL SELECT 'STATUS', 'DISABLED', '停用', 2
    UNION ALL SELECT 'USER_TYPE', 'WEB', 'Web 管理用户', 1
    UNION ALL SELECT 'USER_TYPE', 'CLIENT', '移动端 C 端用户', 2
) AS seed ON seed.dict_code = dict_type.dict_code
WHERE dict_type.`delete_flag` = 'NO'
  AND NOT EXISTS (
      SELECT 1
      FROM `sys_dict_value` AS existing_value
      WHERE existing_value.`dict_type_id` = dict_type.`id`
        AND existing_value.`dict_value` = seed.dict_value
        AND existing_value.`delete_flag` = 'NO'
  );
