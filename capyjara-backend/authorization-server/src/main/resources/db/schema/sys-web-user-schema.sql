CREATE TABLE `sys_web_user` (
    `id`            INT          NOT NULL AUTO_INCREMENT COMMENT '主键',
    `account`       VARCHAR(16)  NOT NULL COMMENT '登录账号，小写规范化',
    `display_name`  VARCHAR(32)  NOT NULL COMMENT '显示名称',
    `email`         VARCHAR(64)  NULL COMMENT '邮箱，可选',
    `mobile`        VARCHAR(16)  NULL COMMENT '手机号，可选',
    `user_status`   VARCHAR(32)  NOT NULL DEFAULT 'ENABLED' COMMENT '用户状态，引用 STATUS 字典值',
    `password_hash` VARCHAR(255) NOT NULL COMMENT 'BCrypt 密码哈希',
    `create_by`     INT          NOT NULL COMMENT '创建人',
    `create_at`     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `update_by`     INT          NOT NULL COMMENT '更新人',
    `update_at`     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
                                    ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    `delete_at`     DATETIME(3)  NULL COMMENT '删除时间，未删除时为空',
    `delete_flag`   VARCHAR(2)   NULL DEFAULT 'NO' COMMENT '删除标记：NO=未删除，NULL=已删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_web_user_account_delete` (`account`, `delete_flag`),
    UNIQUE KEY `uk_sys_web_user_email_delete` (`email`, `delete_flag`),
    UNIQUE KEY `uk_sys_web_user_mobile_delete` (`mobile`, `delete_flag`)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COMMENT='Web 管理用户';
