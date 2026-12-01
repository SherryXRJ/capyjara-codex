# 系统字典设计

> 状态：设计中。本文记录系统字典类型和值模型及首期管理 API 契约；前端页面交互和缓存策略留待后续讨论。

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
- 系统内置字典类型和字典值不允许修改或软删除；新增自定义字典类型和值仍按管理接口规则维护。
- 使用 `built_in_flag` 区分系统内置记录和自定义记录，系统初始化 SQL 将内置记录标记为 `YES`，新增自定义记录默认为 `NO`。
- `dict_code` 和 `dict_value` 写入时去除首尾空格并转为大写；只允许以英文字母开头、后接英文字母/数字/下划线。自定义编码可修改，唯一约束负责避免重复。
- 删除字典类型时若仍有未删除的字典值则拒绝删除，不级联删除。
- 修改字典值编码或删除字典值前检查已知业务引用；仍被引用时拒绝变更。新增业务引用列时，须同步扩展引用检查清单。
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
    `built_in_flag` VARCHAR(3)  NOT NULL DEFAULT 'NO' COMMENT '内置标记：YES=系统内置且不可修改/删除，NO=自定义',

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
    `built_in_flag` VARCHAR(3)   NOT NULL DEFAULT 'NO' COMMENT '内置标记：YES=系统内置且不可修改/删除，NO=自定义',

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

更新或删除管理接口必须检查目标记录的 `built_in_flag`；值为 `YES` 时拒绝修改及软删除。系统默认字典类型和值通过初始化 SQL 显式写入 `YES`，自定义记录依赖默认值 `NO`。该标记支持业务层执行保护，不阻止拥有数据库写权限的用户直接执行 SQL；数据库触发器不作为首期方案。

## 4. 首期管理 API

字典管理 API 位于 Authorization Server，前缀为 `/api/admin/dictionaries`，要求已有用户完成认证；细粒度的角色权限在角色授权模块接入后补充。

MySQL 建表和系统内置数据初始化使用手工脚本 `capyjara-backend/authorization-server/src/main/resources/db/schema/sys-dictionary-schema.sql`。该脚本创建字典表并幂等补齐 `STATUS`、`USER_TYPE` 及其内置值。

| 方法 | 路径 | 用途 |
|---|---|---|
| `GET` | `/api/admin/dictionaries` | 分页查询字典类型，支持 `dictCode`、`dictName` 筛选 |
| `POST` | `/api/admin/dictionaries` | 新增自定义字典类型 |
| `GET` | `/api/admin/dictionaries/{dictTypeId}` | 查询字典类型详情 |
| `PUT` | `/api/admin/dictionaries/{dictTypeId}` | 修改自定义字典类型编码、名称和说明 |
| `DELETE` | `/api/admin/dictionaries/{dictTypeId}` | 删除无有效字典值的自定义类型；存在有效值时拒绝 |
| `GET` | `/api/admin/dictionaries/{dictTypeId}/values` | 分页查询该类型的字典值，支持 `dictValue`、`dictLabel` 筛选 |
| `POST` | `/api/admin/dictionaries/{dictTypeId}/values` | 新增自定义字典值 |
| `GET` | `/api/admin/dictionaries/{dictTypeId}/values/{dictValueId}` | 查询字典值详情 |
| `PUT` | `/api/admin/dictionaries/{dictTypeId}/values/{dictValueId}` | 修改自定义字典值编码、标签和排序 |
| `DELETE` | `/api/admin/dictionaries/{dictTypeId}/values/{dictValueId}` | 删除未被业务数据引用的自定义值；被引用时拒绝 |

列表 API 使用公共 `page`、`size` 参数及 `PageResult<T>`；所有响应使用公共 `ApiResponse<T>`，HTTP 状态和整数业务码遵循 [公共 Web 契约](common-web.md)。`builtInFlag` 由服务端返回但不接受客户端写入。系统内置类型和值的更新或删除返回业务错误；字典编码冲突返回 HTTP 200 和字典专属整数业务码；字典类型仍有值或字典值被业务引用时拒绝删除。

## 5. 已确认字典项

| `dict_code` | `dict_value` | `dict_label` | `sort_order` | 用途 |
|---|---|---|---:|---|
| `STATUS` | `ENABLED` | 启用 | 1 | 用户或菜单可用状态；新建 Web 管理用户和菜单的默认状态 |
| `STATUS` | `DISABLED` | 停用 | 2 | 用户或菜单不可用状态；菜单停用后不展示、不可分配，其关联操作权限不生效 |
| `USER_TYPE` | `WEB` | Web 管理用户 | 1 | 标识 Web 管理用户群体 |
| `USER_TYPE` | `CLIENT` | 移动端 C 端用户 | 2 | 标识移动端 C 端用户群体 |

每个字典类型在 `sys_dict_type` 中保存一条记录；对应字典项在 `sys_dict_value` 中分别引用该类型记录的 `id`。业务表 `user_status`、`menu_status` 保存 `STATUS` 字典值；用户群体字段保存 `USER_TYPE` 字典值。字典关联由业务代码校验，不设置数据库外键。

## 6. 待讨论事项

1. 自定义记录软删除后的恢复策略。
2. 字典值被内置类型以外的新业务字段引用时，如何登记或实现引用检查。


## 7. 首期业务错误码

以下枚举由 Authorization Server 维护，业务拒绝统一返回 HTTP 200 和对应整数 code，失败 data 为 null。

| Code | 枚举名称 | 默认 message |
|---|---|---|
| 20001 | INVALID_DICTIONARY_CODE | 字典编码须以英文字母开头，且仅包含英文字母、数字和下划线 |
| 20002 | DICTIONARY_TYPE_NOT_FOUND | 字典类型不存在 |
| 20003 | DICTIONARY_VALUE_NOT_FOUND | 字典值不存在 |
| 20004 | DICTIONARY_TYPE_CODE_EXISTS | 字典类型编码已存在 |
| 20005 | DICTIONARY_VALUE_EXISTS | 该类型下的字典值编码已存在 |
| 20006 | BUILT_IN_DICTIONARY_IMMUTABLE | 系统内置字典不允许修改或删除 |
| 20007 | DICTIONARY_TYPE_HAS_VALUES | 字典类型仍包含有效字典值 |
| 20008 | DICTIONARY_VALUE_IN_USE | 字典值已被业务数据引用 |
