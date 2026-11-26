# 系统字典设计

> 状态：设计中。本文记录系统字典类型及字典值的表结构约定；管理 API、页面交互和缓存策略留待后续讨论。

## 1. 目标与范围

系统字典用于维护需要集中配置的有限值集合，例如用户状态。字典类型定义一个字典集合，字典值定义该集合下的具体选项。业务表和业务代码引用稳定的英文编码，管理端通过中文标签展示。

本文只讨论字典数据模型，不涵盖用户、角色、权限以及登录认证流程。

## 2. 已确认的设计

- 字典拆分为**字典类型表**和**字典值表**。
- 字典类型使用 `dict_code` 表示，采用有语义的英文大写编码，例如通用状态字典 `STATUS`。
- 字典值使用 `dict_value` 表示，采用有语义的英文大写编码，例如 `ENABLED`、`DISABLED`。
- 字典值的 `dict_label` 保存中文显示名称，例如“启用”“停用”。
- 字典类型使用 `dict_name` 保存名称，`description` 保存说明。
- 字典类型编码唯一；同一字典类型下，字典值唯一。唯一性遵循软删除规则，将 `delete_flag` 纳入唯一索引。
- 不为字典类型或字典值设置启用/停用状态。
- 字典值提供 `sort_order`，按升序排列；数值越小越靠前。
- 用户群体字典类型为 `USER_TYPE`，包含 `WEB`（Web 管理用户）和 `CLIENT`（移动端 C 端用户）。
- 通用状态字典类型为 `STATUS`，包含 `ENABLED`（启用）和 `DISABLED`（停用）。Web 管理用户的 `user_status` 与菜单的 `menu_status` 共用该字典，默认值均为 `ENABLED`。
- 两表均遵守根目录 `AGENTS.md` 的业务表公共字段、自增 `INT` 主键和软删除约定。
- 数据库不创建外键约束；字典值到字典类型的关联完整性由业务代码校验和维护。

## 3. 表结构草案

以下 DDL 是当前讨论方案的结构表达。字符集、字段长度及审计字段的实际类型，可在数据库版本和通用审计字段实现约定确定后再统一校准。

```sql
CREATE TABLE `sys_dict_type` (
    `id`          INT          NOT NULL AUTO_INCREMENT COMMENT '主键',
    `dict_code`   VARCHAR(64)  NOT NULL COMMENT '字典类型编码，如 STATUS',
    `dict_name`   VARCHAR(100) NOT NULL COMMENT '字典类型名称',
    `description` VARCHAR(500) NULL COMMENT '字典类型说明',

    `create_by`   INT          NOT NULL COMMENT '创建人',
    `create_at`   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `update_by`   INT          NOT NULL COMMENT '更新人',
    `update_at`   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
                                  ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    `delete_at`   DATETIME(3)  NULL COMMENT '删除时间，未删除时为空',
    `delete_flag` VARCHAR(2)   NULL DEFAULT 'NO' COMMENT '删除标记：NO=未删除，NULL=已删除',

    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_dict_type_code_delete` (`dict_code`, `delete_flag`)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COMMENT='系统字典类型';
```

```sql
CREATE TABLE `sys_dict_value` (
    `id`            INT          NOT NULL AUTO_INCREMENT COMMENT '主键',
    `dict_type_id`  INT          NOT NULL COMMENT '所属字典类型 ID',
    `dict_value`    VARCHAR(64)  NOT NULL COMMENT '字典值编码，如 ENABLED',
    `dict_label`    VARCHAR(100) NOT NULL COMMENT '中文显示名称',
    `sort_order`    INT          NOT NULL DEFAULT 0 COMMENT '排序值，值越小越靠前',

    `create_by`     INT          NOT NULL COMMENT '创建人',
    `create_at`     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `update_by`     INT          NOT NULL COMMENT '更新人',
    `update_at`     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
                                    ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    `delete_at`     DATETIME(3)  NULL COMMENT '删除时间，未删除时为空',
    `delete_flag`   VARCHAR(2)   NULL DEFAULT 'NO' COMMENT '删除标记：NO=未删除，NULL=已删除',

    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_dict_value_type_value_delete`
        (`dict_type_id`, `dict_value`, `delete_flag`),
    KEY `idx_sys_dict_value_type_sort` (`dict_type_id`, `sort_order`)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COMMENT='系统字典值';
```

`dict_type_id` 是逻辑关联字段，不设置数据库外键。`sys_dict_value` 查询时应限定所属类型和未删除记录，并按 `sort_order` 升序返回。

## 4. 已确认字典项

| `dict_code` | `dict_value` | `dict_label` | `sort_order` | 用途 |
|---|---|---|---:|---|
| `STATUS` | `ENABLED` | 启用 | 1 | 用户或菜单可用状态；新建 Web 管理用户和菜单的默认状态 |
| `STATUS` | `DISABLED` | 停用 | 2 | 用户或菜单不可用状态；菜单停用后不展示、不可分配，其关联操作权限不生效 |
| `USER_TYPE` | `WEB` | Web 管理用户 | 1 | 标识 Web 管理用户群体 |
| `USER_TYPE` | `CLIENT` | 移动端 C 端用户 | 2 | 标识移动端 C 端用户群体 |

每个字典类型在 `sys_dict_type` 中保存一条记录；对应字典项在 `sys_dict_value` 中分别引用该类型记录的 `id`。业务表 `user_status`、`menu_status` 保存 `STATUS` 字典值；用户群体字段保存 `USER_TYPE` 字典值。字典关联由业务代码校验，不设置数据库外键。

## 5. 待讨论事项

1. 字典类型被删除时，若仍有未删除的字典值，应阻止删除，还是由业务代码一并软删除其字典值？
2. 是否提供字典类型与字典值的管理页面/API，以及字典值删除后的恢复策略。
3. 字典值是否允许在业务记录中持久化引用；若允许，删除或修改已被引用的值时需要怎样的保护规则。
4. `dict_code`、`dict_value` 的大小写归一化及命名字符集校验，由后续实现约定细化。
