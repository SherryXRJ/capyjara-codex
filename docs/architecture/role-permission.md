# 角色与权限设计

> 状态：设计中。本文逐步记录角色、菜单及 API 权限模型；已确认全局权限操作目录表、菜单表及菜单操作关联表。当前字典接口暂保持登录认证，待角色授权功能落地后补充 `@PreAuthorize`。

## 1. 目标与范围

本文讨论 Web 管理用户和移动端用户的角色、菜单及 API 权限建模。Web 与移动端授权数据需要隔离，但可以复用相同的数据模型和操作定义。

角色、菜单和操作管理 API 的持久化实现遵循 [后端持久化分层约定](backend-persistence.md)：涉及多个单表 Mapper 的用例由 Repository 组合访问，Service 不直接构造 MyBatis-Plus Wrapper。

## 2. 已确认的设计方向

- 用户可以拥有多个角色；角色可以关联多个菜单和权限。
- Web 管理用户与移动端用户的角色和权限需要隔离，通过相关表字段区分用户群体。
- 角色停用只更新角色状态字段，不删除用户角色或角色授权关联；认证解析时过滤掉停用角色及其权限。
- 删除角色时按软删除约定软删除角色及其用户、菜单、菜单操作关联，并清理对应 Redis 角色缓存和用户角色集合中的角色 ID。
- 菜单采用 `parent_id` 邻接表保存父子关系；根菜单的 `parent_id` 为空。菜单树通常由业务代码根据一次查询结果组装，需要查单个节点完整子树时再使用递归查询。
- 菜单使用 `menu_status` 表示启用/停用，引用通用 `STATUS` 字典，新增菜单默认启用。停用菜单后，该菜单不出现在导航中、不可分配给角色，其关联操作权限也不再生效。
- 菜单用于控制页面和导航可见性；API 权限由后端服务执行校验。菜单可关联多个操作，角色按需获得菜单及其操作权限。
- 后端 API 与前端按钮以统一权限码作为约定：后端接口使用 `@PreAuthorize` 校验，前端按钮使用相同权限码控制显隐。
- 没有对应菜单操作权限码的 API 使用 Spring Security 请求级 `authenticated()` 要求登录认证；涉及用户类型隔离或数据归属的接口仍须执行相应校验。
- 全局操作目录维护可供菜单选择的通用内置操作：查询、新增、删除、修改、导入、导出。操作目录不直接表示用户或角色已经获得权限。
- 六个内置操作编码固定为 `query`、`create`、`delete`、`update`、`import`、`export`，分别与 common-core 的 `PermissionActionEnum` 对应；编码、名称、说明和排序均由代码枚举与 schema 初始化数据共同维护。内置操作不允许修改或删除；管理 API 可新增、修改和删除自定义操作，操作编码创建后保持稳定。
- 项目自行设计的表不创建数据库外键；关联完整性由业务代码校验和维护。

## 3. 全局权限操作目录表

操作目录由不同用户群体共享，因此本表不设置 `user_type`。用户群体隔离由角色、菜单和实际授权关联承载。

```sql
CREATE TABLE `sys_permission_action` (
    `id`           INT          NOT NULL AUTO_INCREMENT COMMENT '主键',
    `action_code`  VARCHAR(32)  NOT NULL COMMENT '操作编码，如 query、create、export',
    `action_name`  VARCHAR(64)  NOT NULL COMMENT '操作名称，如 查询、新增、导出',
    `description`  VARCHAR(255) NULL COMMENT '操作说明',
    `sort_order`   INT          NOT NULL DEFAULT 0 COMMENT '排序值，越小越靠前',
    `built_in_flag` VARCHAR(3)  NOT NULL DEFAULT 'YES' COMMENT '内置标记：YES=系统内置',

    `create_by`    INT          NOT NULL COMMENT '创建人',
    `create_at`    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `update_by`    INT          NOT NULL COMMENT '更新人',
    `update_at`    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
                                   ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    `delete_at`    DATETIME(3)  NULL COMMENT '删除时间，未删除时为空',
    `delete_flag`  VARCHAR(2)   NULL DEFAULT 'NO' COMMENT '删除标记：NO=未删除，NULL=已删除',

    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_permission_action_code_delete`
        (`action_code`, `delete_flag`)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COMMENT='权限操作定义';
```

`action_code` 使用稳定的小写英文语义编码。内置操作由 `PermissionActionEnum` 定义，MySQL 初始化脚本 `authorization-server/src/main/resources/db/schema/sys-permission-action-schema.sql` 幂等写入对应数据。内置操作不允许通过管理 API 新增、修改或软删除。表遵守根目录 `AGENTS.md` 的自增 `INT` 主键、公共审计字段和软删除约定。

操作目录 API 位于 `/api/admin/permission-actions`：分页筛选列表、详情、新增自定义操作、修改自定义操作名称/说明/排序、软删除自定义操作。新增操作编码使用小写英文语义编码；删除已被有效菜单操作关系引用的操作时拒绝删除。导入、导出是可分配给业务菜单的权限操作定义，不代表操作目录本身提供数据导入或导出接口。

## 4. 菜单与操作关联表

### 4.1 菜单表

菜单使用 `parent_id` 邻接表保存树关系，根菜单 `parent_id` 为空。菜单树通常一次查询全部有效记录后由业务代码组装；查找单个节点的完整子树时再使用递归查询。

`menu_status` 引用通用 `STATUS` 字典，新增菜单默认 `ENABLED`。停用菜单后不展示、不允许分配给角色，且该菜单关联的操作权限不再生效。`permission_prefix` 仅用于可授权操作的菜单；纯目录节点可为空。

```sql
CREATE TABLE `sys_menu` (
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
```

### 4.2 菜单操作关联表

该表声明菜单支持哪些全局操作。`user_type` 从菜单记录确定，不在关联表重复保存。`menu_id`、`action_id` 是逻辑关联，不创建数据库外键。

```sql
CREATE TABLE `sys_menu_action` (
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
    UNIQUE KEY `uk_sys_menu_action_pair_delete`
        (`menu_id`, `action_id`, `delete_flag`)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COMMENT='菜单支持的权限操作';
```

停用菜单时，菜单操作关联记录可以保留，但运行时计算角色权限必须排除该菜单及其操作。重新启用后，操作定义仍保留；角色授权是否恢复取决于后续确定的角色授权关联规则。

## 5. 当前权限码构想

菜单维护小写权限前缀，例如 `sys:user`；菜单选择操作目录中的小写操作编码后，可组合出全小写权限码，例如 `sys:user:query`、`sys:user:create`。后端代码在相应 API 上校验权限码，前端使用当前用户的权限码控制按钮显隐。页面功能和操作可以调整，权限码作为前后端约定维护；调整时同步更新后端注解、前端引用和 Redis 映射。

同一权限码可以由一个或多个后端 API 使用，接口在代码中通过 `@PreAuthorize` 声明所需权限；前端按钮使用对应权限码显隐。没有对应菜单操作权限码的 API 使用请求级 `authenticated()`。

## 6. 角色表

角色表只保存角色定义，不直接存用户、菜单或操作授权关系。Web 与移动端角色通过 `user_type` 区分；角色状态引用通用 `STATUS` 字典，新建角色默认 `ENABLED`。角色停用仅修改 `role_status`，认证时过滤该角色；删除角色则软删除角色及其全部关联记录。

```sql
CREATE TABLE `sys_role` (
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
```

唯一约束限定同一用户群体中的有效角色编码；软删除后可复用编码。角色名称不要求唯一。首版不添加按用户群体、删除状态和角色状态筛选的普通索引，后续依据实际查询和数据规模再评估。

## 7. 角色菜单与角色菜单操作关联表

角色菜单授权分为两张关联表：`sys_role_menu` 表示菜单可见授权，`sys_role_menu_action` 表示该角色在该菜单下获得的具体操作。即使角色可见某个页面但没有按钮操作，也可以只保留角色菜单记录。

目录菜单只作为树结构节点，不单独直接授权。角色直接选择页面菜单时，`sys_role_menu` 同时保存该页面及其所有祖先目录节点；不增加字段区分直接授权和父节点。父目录只用于构建导航，不继承页面的操作权限。菜单树层级关系应确保页面的祖先为目录节点。

撤销页面授权时，业务代码软删除对应的 `sys_role_menu` 记录及该授权下的 `sys_role_menu_action` 操作记录；重新授权页面后需重新选择操作。业务代码再根据角色剩余的页面授权重新计算祖先目录记录；某父目录不再是任何已授权页面的祖先时，将其关联记录软删除。实现时可在角色授权变更时根据 `parent_id` 遍历菜单树，不需要在每次读取时递归查数据库。

```sql
CREATE TABLE `sys_role_menu` (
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
```

```sql
CREATE TABLE `sys_role_menu_action` (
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
```

两表不创建数据库外键。业务代码需校验角色和菜单的 `user_type` 一致、菜单操作属于该菜单；只有角色对菜单的有效授权存在且菜单启用时，关联操作才可产生有效权限。

## 8. 用户角色关联表

Web 管理用户和移动端用户使用统一的用户角色关联表，通过 `user_type` 区分 `user_id` 所属的用户表。一个用户可以关联多个角色；角色与用户的多对多关系由本表记录。`role_id` 对应角色表，用户类型与角色的用户群体一致性由业务代码校验。

```sql
CREATE TABLE `sys_user_role` (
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
```

用户 ID、角色 ID 与用户群体的关联不创建数据库外键，由业务代码校验。该设计允许同一用户拥有多个角色，也允许一个角色分配给多个用户。

## 9. Redis 权限与菜单缓存结构

MySQL 是角色、菜单、操作和授权关系的事实来源；Redis 保存供运行时鉴权和前端菜单查询使用的派生数据。JWT 携带用户 ID 和 `user_type`，不携带完整权限清单。`user_type` 取值为 `WEB` 或 `CLIENT`，并参与 Key 命名以隔离两类用户及授权数据。

角色、用户角色、菜单及权限映射等授权相关 Redis Key 不设置 TTL。服务启动时从 MySQL 预热加载授权数据，缓存未完成加载前服务不处理依赖该缓存的认证授权请求；Session、授权码、Token 等有生命周期的安全状态仍按各自生命周期设置 TTL。

| Key | Redis 类型 | 内容 |
|---|---|---|
| `authz:v1:user:{userType}:{userId}:roles` | Set | 用户关联的角色 ID |
| `authz:v1:role:{userType}:{roleId}:status` | String | 角色状态，如 `ENABLED`、`DISABLED` |
| `authz:v1:role:{userType}:{roleId}:menu-ids` | Set | 角色可见菜单 ID，包含页面及其祖先目录 |
| `authz:v1:role:{userType}:{roleId}:permission-ids` | Set | 角色获得的权限 ID，成员为 `sys_menu_action.id` |
| `authz:v1:permission-id-code:{userType}` | Hash | 权限 ID 到权限码的映射；Field 为 `sys_menu_action.id`，Value 为组合后的权限码 |
| `authz:v1:menu:{userType}:{menuId}` | Hash | 菜单展示数据，如父菜单、名称、类型、路由、状态、图标和排序 |

`role:permission-ids` 直接根据数据库授权关系生成，来源为有效的 `sys_role_menu_action.menu_action_id`；有效权限还需对应有效的角色菜单授权、菜单操作关联和已启用菜单。角色授权集合不重复存权限码。

权限码由 `sys_menu.permission_prefix` 与 `sys_permission_action.action_code` 组合，例如 `sys:user` + `query` 得到 `sys:user:query`。组合结果写入 `permission-id-code` Hash。权限码不重复保存在 `sys_menu_action` 表中，避免与菜单前缀和操作编码产生重复数据。

Spring Security 在 JWT 转换为 `Authentication` 时，从用户角色集合加载角色 ID，过滤状态不是 `ENABLED` 的角色，再合并有效角色的权限 ID，通过 `permission-id-code` Hash 转成 `GrantedAuthority` 权限码。`@PreAuthorize` 随后在当前请求的 `Authentication` 中校验权限。权限码变化时更新 ID 到权限码的映射；角色权限 ID 集合只有在授权关系变化或权限变为无效时才需重算。

## 10. Redis 权限缓存更新流程

MySQL 保存角色与授权关系，作为权限数据的事实来源；Redis 保存运行时使用的用户角色集合和角色权限集合。资源请求时从 Redis 获取用户角色及其权限并完成校验，不在 JWT 中携带完整权限清单。

```mermaid
flowchart TD
    A[管理端提交角色或权限变更] --> B[校验变更并开启 MySQL 事务]
    B --> C[写入角色、菜单、操作或用户角色关联]
    C --> D[提交 MySQL 事务]
    D --> E{变更影响范围}
    E -->|用户角色关系变化| F[更新该用户的 Redis 角色集合]
    E -->|角色启用状态变化| G[更新角色状态缓存]
    E -->|角色删除| H[软删除角色关联并清理角色及用户缓存]
    E -->|角色授权变化| I[重新计算受影响角色的权限集合]
    E -->|菜单或操作定义变化| J[查找关联角色并重新计算权限集合]
    F --> K[写入 Redis]
    G --> K
    H --> K
    I --> K
    J --> K
    K --> L{刷新成功?}
    L -->|是| M[返回变更完成]
    L -->|否| N[记录待刷新任务并重试]
    N --> O[重新读取 MySQL 最新授权状态]
    O --> K
```

权限缓存按角色存放权限 ID，并单独缓存用户的角色集合，避免角色变更时逐个清理所有关联用户的完整权限副本。服务启动时以 MySQL 当前有效数据预热或重建授权缓存，并清理由已删除或失效数据遗留的旧 Key。菜单名称、图标、排序等展示信息变化只需刷新菜单展示缓存；菜单启停或菜单操作关系变化会影响角色权限 ID 集合，权限前缀或操作编码变化则更新权限 ID 到权限码的映射。

Redis 刷新发生在 MySQL 提交之后。若刷新失败，数据库变更已经提交，服务需记录待处理状态并可靠重试；在缓存追平前可能仍有短暂的旧权限窗口。后续可用事务 Outbox 在数据库事务中记录刷新事件，再由消费者重试处理。

## 11. 待讨论事项

1. 角色物理清理或历史关联数据归档策略。
2. 后续新增权限操作类型时，如何同步扩展枚举、初始化脚本和管理端展示。

当前用户模型、字典拟定权限矩阵与接入边界见 [公共安全设计](common-security.md)。字典当前维持已登录保护，方法授权随角色功能实现。

## 12. 菜单管理 API（本期实现）

管理接口要求 Web 管理用户完成登录，写请求沿用现有 CSRF 保护；方法级权限校验待角色授权功能实现后接入。当前接口维护 MySQL 菜单定义，不提供当前用户导航接口。第 9、10 节的运行时权限 Redis 派生数据随角色授权模块接入，本期不启用未完成的授权缓存。

| 方法 | 路径 | 功能 |
|---|---|---|
| GET | `/api/admin/menus` | 菜单树，`userType` 默认 WEB，支持 menuName、menuStatus 筛选 |
| GET | `/api/admin/menus/{menuId}` | 详情 |
| POST | `/api/admin/menus` | 新增，默认 ENABLED |
| PUT | `/api/admin/menus/{menuId}` | 编辑 |
| PUT | `/api/admin/menus/{menuId}/status` | 启停，入参 menuStatus |
| DELETE | `/api/admin/menus/{menuId}` | 软删除 |
| GET | `/api/admin/menus/{menuId}/actions` | 已配置的全局操作 ID 数组 |
| PUT | `/api/admin/menus/{menuId}/actions` | 整组保存 actionIds |

新增字段：userType、parentId（根节点 null）、menuCode、menuName、menuType（DIRECTORY/PAGE）、routeUrl、permissionPrefix、icon、sortOrder。menuCode 使用小写英文开头、后接小写英文/数字/下划线；permissionPrefix 可空，非空时为至少两段小写语义编码，如 sys:user。名称、代码等字段长度以表结构及请求 DTO 校验为准。目录不配置操作权限前缀；页面配置非空操作集合前必须提供前缀。内置 STATUS、USER_TYPE 的稳定值用于状态与用户群体校验，不允许移动菜单改变用户群体。

编辑使用新增字段中的可变字段，排除 userType、menuType：用户群体和类型创建后固定，接口拒绝提交非空的这两个字段；menuCode 和 permissionPrefix 允许修改，按同用户群体有效记录唯一约束校验。parentId 可改为 null 或同用户群体有效目录 ID，不允许形成环。已有操作的页面不得清空前缀。详情与树节点包含 id、上述字段、menuStatus、children；详情 children 为空，树按 sortOrder、id 升序组织。管理树可以展示停用菜单；筛选保留匹配节点及其祖先，不将祖先保留解释为当前用户获得授权。

删除规则已确认：有有效子菜单时拒绝；有有效 sys_role_menu 授权时拒绝；其他菜单软删除，并在同一事务内软删除 sys_menu_action。角色授权表未安装时跳过该表查询，后续角色写入需校验菜单有效性；并发一致性方案按项目约束另行确认。

**临时过渡记录**：当前 MenuSchemaMapper 仅用于角色模块尚未初始化 sys_role_menu 表期间的存在性检查，不是长期业务设计。角色模块将该表纳入必需初始化结构后，移除 MenuSchemaMapper、对应 XML 及 MenuRepository 中的存在性检查依赖；菜单删除直接通过 SysRoleMenuMapper 检查有效授权，不再在业务请求中探测数据库结构。届时同步调整集成测试，缺少必需表应作为环境初始化问题处理。

操作配置使用最终 actionIds 数组，禁止重复、空值、负数及不存在/已删除操作。保存时软删除所有旧关联，再插入所有本次关联；空数组清空配置，即使选择不变也生成新的关联 ID。用户已确认此替换方式：角色模块接入后，旧角色操作关联不能自动转移到新 ID，须同步撤销旧关联、重算授权缓存并重新授权。修改权限前缀时也须同步重建权限 ID 到权限码映射；当前尚无运行时角色授权缓存消费者。

菜单 Repository 聚合单表 Mapper，XML 位于 resources/mapper/menu 和 resources/mapper/role。业务写入保持事务，软删除维护全部审计字段。项目禁止使用 SELECT ... FOR UPDATE：菜单、父目录及操作有效性通过普通查询校验，按 ID 和有效标记更新。数据库唯一约束继续保护编码、前缀及有效操作关联的唯一性；普通查询校验不保证移动节点、删除父节点和并发新增子节点等跨记录操作串行执行，也不保证操作校验后不会被并发删除。这些并发边界不由事务本身消除，更强一致性方案须另行讨论。业务日志在写操作执行后直接输出，不绑定事务回调，也不表示事务已提交。

错误码使用角色与权限号段：40001 菜单不存在、40002 非法父目录/循环、40003 编码或前缀冲突、40004 字段规则不合法、40005 存在子菜单、40006 已授予角色、40007 非法操作选择、40008 有操作时不可清空前缀；均由 MenuApiErrorCodeEnum 定义，预期业务拒绝 HTTP 200，安全响应仍为 401/403。

初始化使用 `sys-menu-schema.sql` 和 `sys-permission-action-schema.sql`（菜单操作关联及六项内置操作）。不自动初始化原型中的菜单业务数据。测试包括树筛选祖先保留、父节点/循环校验、类型和用户群体不可变、删除保护、整组操作替换、HTTP 参数绑定及可选真实 MySQL 回滚验证。
