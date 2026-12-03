CREATE TABLE IF NOT EXISTS `sys_permission_action` (
    `id`             INT          NOT NULL AUTO_INCREMENT COMMENT '主键',
    `action_code`    VARCHAR(32)  NOT NULL COMMENT '稳定操作编码',
    `action_name`    VARCHAR(64)  NOT NULL COMMENT '操作名称',
    `description`    VARCHAR(255) NULL COMMENT '操作说明',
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
    UNIQUE KEY `uk_sys_permission_action_code_delete` (`action_code`, `delete_flag`)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COMMENT='权限操作定义';

CREATE TABLE IF NOT EXISTS `sys_menu_action` (
    `id`           INT          NOT NULL AUTO_INCREMENT COMMENT '主键',
    `menu_id`      INT          NOT NULL COMMENT '菜单 ID',
    `action_id`    INT          NOT NULL COMMENT '全局操作定义 ID',

    `create_by`    INT          NOT NULL COMMENT '创建人',
    `create_at`    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `update_by`    INT          NOT NULL COMMENT '更新人',
    `update_at`    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
                                   ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    `delete_at`    DATETIME(3)  NULL COMMENT '删除时间，未删除时为空',
    `delete_flag`  VARCHAR(2)   NULL DEFAULT 'NO' COMMENT '删除标记：NO=未删除，NULL=已删除',

    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_menu_action_pair_delete` (`menu_id`, `action_id`, `delete_flag`),
    KEY `idx_sys_menu_action_action_id_delete` (`action_id`, `delete_flag`)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COMMENT='菜单支持的权限操作';

INSERT INTO `sys_permission_action`
    (`action_code`, `action_name`, `description`, `sort_order`, `built_in_flag`,
     `create_by`, `update_by`, `delete_flag`)
VALUES
    ('query',  '查询', '查询数据', 1, 'YES', 0, 0, 'NO'),
    ('create', '新增', '新增数据', 2, 'YES', 0, 0, 'NO'),
    ('delete', '删除', '删除数据', 3, 'YES', 0, 0, 'NO'),
    ('update', '修改', '修改数据', 4, 'YES', 0, 0, 'NO'),
    ('import', '导入', '导入数据', 5, 'YES', 0, 0, 'NO'),
    ('export', '导出', '导出数据', 6, 'YES', 0, 0, 'NO')
ON DUPLICATE KEY UPDATE `id` = `id`;
