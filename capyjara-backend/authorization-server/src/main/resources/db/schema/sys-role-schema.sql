CREATE TABLE IF NOT EXISTS `sys_role` (
    `id`           INT          NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_type`    VARCHAR(16)  NOT NULL COMMENT '所属用户群体，引用 USER_TYPE 字典值',
    `role_code`    VARCHAR(64)  NOT NULL COMMENT '稳定角色编码',
    `role_name`    VARCHAR(64)  NOT NULL COMMENT '角色名称',
    `description`  VARCHAR(255) NULL COMMENT '角色说明',
    `role_status`  VARCHAR(32)  NOT NULL DEFAULT 'ENABLED' COMMENT '角色状态，引用 STATUS 字典值',

    `create_by`    INT          NOT NULL COMMENT '创建人',
    `create_at`    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `update_by`    INT          NOT NULL COMMENT '更新人',
    `update_at`    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
                                   ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    `delete_at`    DATETIME(3)  NULL COMMENT '删除时间，未删除时为空',
    `delete_flag`  VARCHAR(2)   NULL DEFAULT 'NO' COMMENT '删除标记：NO=未删除，NULL=已删除',

    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_role_type_code_delete`
        (`user_type`, `role_code`, `delete_flag`)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COMMENT='系统角色';

CREATE TABLE IF NOT EXISTS `sys_role_menu` (
    `id`           INT          NOT NULL AUTO_INCREMENT COMMENT '主键',
    `role_id`      INT          NOT NULL COMMENT '角色 ID',
    `menu_id`      INT          NOT NULL COMMENT '菜单 ID',

    `create_by`    INT          NOT NULL COMMENT '创建人',
    `create_at`    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `update_by`    INT          NOT NULL COMMENT '更新人',
    `update_at`    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
                                   ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    `delete_at`    DATETIME(3)  NULL COMMENT '删除时间，未删除时为空',
    `delete_flag`  VARCHAR(2)   NULL DEFAULT 'NO' COMMENT '删除标记：NO=未删除，NULL=已删除',

    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_role_menu_pair_delete`
        (`role_id`, `menu_id`, `delete_flag`)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COMMENT='角色菜单授权';

CREATE TABLE IF NOT EXISTS `sys_role_menu_action` (
    `id`              INT          NOT NULL AUTO_INCREMENT COMMENT '主键',
    `role_menu_id`    INT          NOT NULL COMMENT '角色菜单授权 ID',
    `menu_action_id`  INT          NOT NULL COMMENT '菜单支持的操作 ID',

    `create_by`       INT          NOT NULL COMMENT '创建人',
    `create_at`       DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `update_by`       INT          NOT NULL COMMENT '更新人',
    `update_at`       DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
                                        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    `delete_at`       DATETIME(3)  NULL COMMENT '删除时间，未删除时为空',
    `delete_flag`     VARCHAR(2)   NULL DEFAULT 'NO' COMMENT '删除标记：NO=未删除，NULL=已删除',

    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_role_menu_action_pair_delete`
        (`role_menu_id`, `menu_action_id`, `delete_flag`)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COMMENT='角色菜单操作授权';

CREATE TABLE IF NOT EXISTS `sys_user_role` (
    `id`           INT          NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_type`    VARCHAR(16)  NOT NULL COMMENT '用户群体，引用 USER_TYPE 字典值',
    `user_id`      INT          NOT NULL COMMENT '用户 ID，对应 user_type 所属用户表',
    `role_id`      INT          NOT NULL COMMENT '角色 ID',

    `create_by`    INT          NOT NULL COMMENT '创建人',
    `create_at`    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `update_by`    INT          NOT NULL COMMENT '更新人',
    `update_at`    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
                                   ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    `delete_at`    DATETIME(3)  NULL COMMENT '删除时间，未删除时为空',
    `delete_flag`  VARCHAR(2)   NULL DEFAULT 'NO' COMMENT '删除标记：NO=未删除，NULL=已删除',

    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_user_role_pair_delete`
        (`user_type`, `user_id`, `role_id`, `delete_flag`)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COMMENT='用户角色关联';
