# 系统字典设计

> 状态：设计中。本文记录系统字典类型和值模型及首期管理 API 契约；前端页面交互和缓存策略留待后续讨论。

## 1. 目标与范围

系统字典用于维护需要集中配置的有限值集合，例如用户状态。字典类型定义一个字典集合，字典值定义该集合下的具体选项。业务表和业务代码引用稳定的英文编码，管理端通过中文标签展示。

本文只讨论字典数据模型，不涵盖用户、角色、权限以及登录认证流程。

字典管理与缓存实现遵循 [后端持久化分层约定](backend-persistence.md)：字典 Repository 聚合类型和值 Mapper，Service 负责业务规则；分页 Repository 返回 MyBatis-Plus `Page`，Service 转换为公共 `PageResult`。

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
- 修改或删除字典值时不检查业务数据引用。删除字典值前由管理端弹窗提醒：已保存该编码的业务数据不会自动同步修改；用户确认后继续软删除。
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
| `DELETE` | `/api/admin/dictionaries/{dictTypeId}/values/{dictValueId}` | 软删除自定义值；业务引用不做后端校验 |

列表 API 使用公共 `page`、`size` 参数及 `PageResult<T>`；所有响应使用公共 `ApiResponse<T>`，HTTP 状态和整数业务码遵循 [公共 Web 契约](common-web.md)。`builtInFlag` 由服务端返回但不接受客户端写入。系统内置类型和值的更新或删除返回业务错误；字典编码冲突返回 HTTP 200 和字典专属整数业务码；字典类型仍有有效字典值时拒绝删除。自定义字典值删除前由前端提醒现有业务数据不会随字典删除而更新，后端不检查该字典值是否被业务数据引用。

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
2. 删除后仍保存旧字典编码的业务数据，展示或清理策略。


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


## 8. 前端字典选项查询

`GET /api/dictionaries?codes=STATUS,USER_TYPE` 要求已登录，供页面或表单批量加载字典选项。当前选项读取使用 JetCache + Redis，策略见第 9、10 节。响应设置 `Cache-Control: no-store`，前端将结果保存在当前页面状态中。

`codes` 必填，一次最多 50 项。编码长度不超过 64，遵循大写字典编码规则。重复编码合并，结果按请求编码顺序组织。缺失、空值、格式不合法或超出上限返回 HTTP 200 / code=10001。任一类型不存在或已软删除时，整体返回 HTTP 200 / code=20002。有效类型没有有效值时返回空数组。值按 sortOrder、id 升序排列，仅包含未删除记录。

成功返回 HTTP 200 / code=200，data 为以类型编码为键的对象，每个值为 `{value, label, sortOrder}` 数组。例如 `{"STATUS":[{"value":"ENABLED","label":"启用","sortOrder":1}]}`。选项查询提供稳定编码和标签，管理操作继续使用第 4 节接口。


## 9. 字典缓存策略

> 状态：JetCache 迁移已实现。实施与维护流程见 [字典 Skill](../../.codex/skills/authorization-server-dictionary/SKILL.md)。

### 缓存范围与查询

MySQL 保存字典事实数据，字典选项采用 JetCache 的 REMOTE 模式访问 Redis，按 dictCode 缓存完整、有序的选项列表，字段为 value、label、sortOrder。管理分页、编辑详情和业务写入合法性校验查询 MySQL。Session、OAuth2Authorization、验证码和登录失败状态按各自专题维护。

批量接口保持 GET /api/dictionaries，DictionaryQueryService 去重并按编码调用独立 Bean 的 DictionaryCacheService。单类型查询改用 @Cached，以 args[0] 指定键。名称、area、键转换规则在查询、预热和失效操作之间保持一致。有效类型无值时缓存空列表；不存在或已软删除的类型返回领域错误。前端响应保持整数业务码和 Cache-Control: no-store。

### 公共缓存集成

字典依赖 common-cache，连接集成、Jackson 3、TTL 默认/覆盖、命名、事务提交后失效和故障日志遵循 [公共缓存设计](cache.md)。业务提供 DictionaryOptionResponse DTO，验证其列表、record、中文和空列表的往返。

字典使用公共默认 TTL，默认 10 分钟。外部变量与旧配置兼容规则见 [公共缓存设计](cache.md#4-序列化连接与启用)。字典读取和回填失败时使用 MySQL 结果。

### 写入失效与故障处理

数据库事务提交后删除相关缓存，下次查询重建。类型新增、普通修改、删除清除该编码；类型编码变更清除旧、新编码；值的新增、修改、删除清除所属类型编码。事务回滚时保留原缓存。通过公共事务回调能力调用 JetCache 删除 API，检查删除返回结果；不能仅用方法正常返回代替数据库提交成功。

事务回调、删除返回结果检查与重试复用 common-cache 的实现，遵循 [公共缓存设计](cache.md#5-事务与一致性)。字典维护受影响类型编码集合，数据库故障返回系统错误；并发旧值回填仍可能短暂出现。

启动预热继续调用带 @Cached 的独立 Bean。预热失败记录告警，正常读取继续回填。首期使用 Redis 远程缓存，后续两级缓存、自动刷新及限流分别评估。

## 10. JetCache 改造清单

### 阶段一：固定版本与最小验证

当前基线为 Java 25、Boot 4.0.10 和父 POM 管理的 Spring 依赖。2026-12-03 采用稳定版本 JetCache 2.7.9，未采用此前候选 2.8.0.RC。版本、连接及 Jackson 3 集成以 [公共缓存设计](cache.md) 为准。

先验证应用启动、方法代理、连接复用、TTL、Jackson 3 与自定义 DTO 回读。只有实际验证通过才记录兼容结论。

### 阶段二：迁移现有字典实现

| 当前文件/能力 | 改造方式 |
|---|---|
| 父 POM、common-cache 与 AS POM | 聚合 common-cache、集中锁定 JetCache 版本；AS 依赖公共模块，检查 Spring Cache starter 消费者后调整 |
| DictionaryCacheConfiguration | 公共 JetCache 集成迁入 common-cache，AS 提供启用范围及字典所需类型与策略 |
| DictionaryCacheService | @Cacheable 改为 @Cached，保留数据库加载逻辑和轻量 DTO |
| DictionaryQueryService | 保留批量接口的去重、按编码调用和组装 |
| common-cache/CacheInvalidator | 提供事务提交后删除与重试，字典传入缓存标识与类型编码；首次读取前也可根据 @Cached 定义创建缓存并失效 |
| DictionaryManagementService | 保留各写入后的失效 Key 范围 |
| DictionaryCacheWarmup | 继续通过代理调用查询服务 |
| application.yml | JetCache 全局策略、开关、连接引用和原 TTL 配置的迁移说明 |
| 缓存测试 | 从 Spring Cache API 断言迁移为 JetCache 结果和外部可观察行为断言 |

common-cache 已创建，authorization-server 已接入。公共职责以 [公共缓存设计](cache.md) 为准。

### 阶段三：Key 切换与验收

字典新缓存使用独立 v2 命名空间，实际 name 为 capyjara:authorization-server:dictionary:v2:，Redis Key 为该名称拼接类型编码。旧 v1 数据等待 TTL 过期。发布时协调旧、新实例切换，避免混合版本持续修改各自缓存后相互不可见；回滚时处理旧缓存可能过期前的陈旧数据。

验收覆盖冷加载、热命中、TTL 优先级、JSON/DTO 往返、空列表、缺失类型、启动预热、CRUD 失效、类型改名、事务回滚、多实例共享和 Redis 故障处理。继续执行 Session、OAuth2、验证码与锁定回归。真实存储测试使用独立字典和缓存键，结束后清理。

2026-12-03 验证：公共缓存 7 项与 Authorization Server 34 项测试通过，其中真实 MySQL/Redis 9 项。已验证 TTL 覆盖、Redis 故障回源、失效失败重试、回滚、改名、JSON/DTO 和认证/协议回归。未运行多应用实例并发发布验证，最终一致性窗口仍适用。

### 核对依据

- [JetCache 发布记录](https://github.com/alibaba/jetcache/releases)
- [官方兼容说明](https://github.com/alibaba/jetcache/blob/master/docs/CN/Compatibility.md)
- [方法缓存与注解](https://github.com/alibaba/jetcache/blob/master/docs/CN/MethodCache.md)
- [配置与序列化规则](https://github.com/alibaba/jetcache/blob/master/docs/CN/Config.md)

## 11. Postman 联调入口

[字典 Collection 文件](../postman/capyjara-dictionary.postman_collection.json) 包含类型管理、值管理和批量选项查询共 11 个请求。导入会创建独立的 `Capyjara - 字典接口` Collection，可将其“字典管理”目录移动到现有 Capyjara 集合；不会自动合并原集合。

当前管理接口使用 Session，须先通过现有登录请求建立同域 Cookie。写操作还须携带有效 CSRF Header；认证机制及响应边界见 [认证专题](authentication.md)。文件中的 dictionaryBaseUrl、dictionaryTypeId、dictionaryValueId、dictionaryCsrfToken 为联调变量，填写方式见 Collection 描述。导出文件不保存真实凭据或 Cookie。

修改接口后同步更新该文件，尤其核对路径、分页筛选、请求体及认证方式。分页转换、异常转换等内部重构不改变接口契约；业务查询使用普通读取，不使用查询悲观锁；事务、唯一约束、软删除与提交后缓存失效仍按本专题执行。普通读取后的跨记录校验不保证并发请求间的串行执行，需要更强一致性时另行确认方案。

STATUS、USER_TYPE 的公共代码枚举及与数据库字典的职责划分见 [公共核心契约](common-core.md)。自定义字典不生成公共枚举。
