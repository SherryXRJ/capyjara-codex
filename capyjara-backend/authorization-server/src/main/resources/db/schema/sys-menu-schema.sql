CREATE TABLE IF NOT EXISTS `sys_menu` (
    `id`                INT          NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_type`         VARCHAR(16)  NOT NULL COMMENT '用户群体，引用 USER_TYPE 字典值',
    `parent_id`         INT          NULL COMMENT '父菜单 ID，根菜单为空',
    `menu_code`         VARCHAR(64)  NOT NULL COMMENT '菜单编码',
    `menu_name`         VARCHAR(64)  NOT NULL COMMENT '菜单名称',
    `menu_type`         VARCHAR(16)  NOT NULL COMMENT '菜单类型，如 DIRECTORY、PAGE',
    `route_url`         VARCHAR(255) NULL COMMENT '前端路由路径',
    `permission_prefix` VARCHAR(128) NULL COMMENT '权限前缀，如 sys:user',
    `menu_status`       VARCHAR(32)  NOT NULL DEFAULT 'ENABLED' COMMENT '菜单状态，引用 STATUS 字典值',
    `icon`              VARCHAR(64)  NULL COMMENT '图标标识',
    `sort_order`        INT          NOT NULL DEFAULT 0 COMMENT '同级排序值，越小越靠前',

    `create_by`         INT          NOT NULL COMMENT '创建人',
    `create_at`         DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `update_by`         INT          NOT NULL COMMENT '更新人',
    `update_at`         DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
                                         ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    `delete_at`         DATETIME(3)  NULL COMMENT '删除时间，未删除时为空',
    `delete_flag`       VARCHAR(2)   NULL DEFAULT 'NO' COMMENT '删除标记：NO=未删除，NULL=已删除',

    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_menu_type_code_delete`
        (`user_type`, `menu_code`, `delete_flag`),
    UNIQUE KEY `uk_sys_menu_type_prefix_delete`
        (`user_type`, `permission_prefix`, `delete_flag`),
    KEY `idx_sys_menu_type_status_parent_sort`
        (`user_type`, `delete_flag`, `menu_status`, `parent_id`, `sort_order`)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COMMENT='系统菜单';
