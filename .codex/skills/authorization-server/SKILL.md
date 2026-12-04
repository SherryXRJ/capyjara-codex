---
name: authorization-server
description: 在本项目规划、实现或维护 Authorization Server 时使用；提供模块公共约定并按任务路由至 OAuth2、登录认证及字典专题 Skill。
---

# Authorization Server 工作入口

## 职责与事实来源

Authorization Server 承担 OAuth2/OIDC、本地认证和架构文档分配的管理 API。Gateway/BFF 的浏览器 Client、WebSession、Token Relay，以及 Resource Server 的 JWT 验证和运行时授权，按各自专题处理。项目约束遵循根目录 AGENTS.md，服务边界见 [overview.md](../../../docs/architecture/overview.md)。

## 按任务读取专题

只读取当前任务相关专题，跨专题变更同时检查双方契约。各专题沿用本入口的工程、包结构和实施约定。

| 工作范围 | Skill | 架构事实 |
|---|---|---|
| OAuth2/OIDC、客户端、Token、授权状态 | [OAuth2](../authorization-server-oauth2/SKILL.md) | [OAuth2 专题](../../../docs/architecture/oauth2-authorization.md) |
| 登录、验证码、锁定、Session、认证响应 | [登录认证](../authorization-server-authentication/SKILL.md) | [认证专题](../../../docs/architecture/authentication.md) |
| 字典 CRUD、选项查询、Redis 缓存 | [字典](../authorization-server-dictionary/SKILL.md) | [字典专题](../../../docs/architecture/dictionary.md) |
| 用户管理、管理员密码重置 | 本入口通用流程 | [用户专题](../../../docs/architecture/users.md) |
| 角色管理与菜单操作授权关系 | [角色管理](../authorization-server-role/SKILL.md) | [角色权限专题](../../../docs/architecture/role-permission.md) |
| 菜单管理及运行时权限接入 | 本入口通用流程 | [角色权限专题](../../../docs/architecture/role-permission.md) |
| 公共响应、错误码、分页 | [Common Web](../backend-common-web/SKILL.md) | [公共契约](../../../docs/architecture/common-web.md) |
| 当前用户模型、参数注解、全局获取 | [登录认证](../authorization-server-authentication/SKILL.md) | [公共安全设计](../../../docs/architecture/common-security.md) |
| JetCache 业务缓存公共集成 | 本入口通用流程及消费者专题 | [公共缓存设计](../../../docs/architecture/cache.md) |
| 远程 MySQL/Redis 联调 | [本地调试](../local-dev-debug/SKILL.md) | 本机外部配置 |

用户与角色权限在开始具体功能开发时，按实际内容补充独立 Skill。

## 后端工程布局

- 跨模块稳定字典枚举统一使用 common-core 的 UserTypeEnum、EnableStatusEnum，边界见 [公共核心契约](../../../docs/architecture/common-core.md)。公共枚举保持无框架依赖，不重复定义在业务服务内；变更编码时同步核对初始化 SQL、Token 与 Session 兼容性。

- 仓库根目录下的 `capyjara-backend/` 是后端 Maven 父工程目录，顶层 POM 聚合 `authorization-server` 和 `common`；公共模块位于 `common/common-core`、`common/common-web`、`common/common-security`、`common/common-cache`，继承公共聚合父 POM `common/pom.xml`。业务模块按需依赖具体公共模块，前端等非后端工程仍位于仓库根目录。
- `common-web` 只放跨模块稳定复用的 API 响应结构与错误码契约。Authorization Server 的认证/OAuth 错误映射和其他业务域错误仍由各自模块负责；OAuth2/OIDC 协议端点不使用项目 API 响应包装。
- 新建或修改公共响应契约时，按 [Backend Common Web Skill](../backend-common-web/SKILL.md) 处理；认证业务错误码仍按认证专题和本模块实现，不迁入 `common-web`。
- 后端业务缓存统一采用 JetCache + Redis，已接入的 `common-cache` 提供公共配置、Jackson 3 与提交后失效，职责以 [公共缓存设计](../../../docs/architecture/cache.md) 为准。业务直接使用 JetCache 注解及 API，负责缓存名称、业务 Key、特殊 TTL 和失效范围。
- 从仓库根目录使用 `-f capyjara-backend/pom.xml -pl authorization-server -am` 运行 Authorization Server reactor 命令；公共子模块可通过 `-pl :common-web -am` 按 artifactId 选择。修改工程时核对顶层聚合和 common 父子继承路径，业务服务直接放在 capyjara-backend/，公共模块放在其 common/ 下。

## Java 包结构

- 本模块业务代码按技术层划分一级包：`controller`、`service`、`mapper`、`entity`；当业务用例要组合多个 Mapper 时增加 `repository` 层。每层可按业务域增加子包，例如用户持久化使用 `mapper.user`、`entity.user`，字典管理使用 `controller.dictionary`、`service.dictionary`、`repository.dictionary`、`mapper.dictionary`、`entity.dictionary`。
- Mapper 接口仅声明方法，不使用 `@Select`、`@Update` 等注解承载 SQL。SQL 统一放在 `src/main/resources/mapper/` 下，按业务域和 Mapper 名称组织 XML，并用完整接口名作为 `namespace`；`application.yml` 配置 `mybatis-plus.mapper-locations: classpath*:/mapper/**/*.xml`，`@MapperScan` 扫描 `com.capyjara.authorizationserver.mapper` 根包。
- 业务 Service/Repository 统一通过 MyBatis Mapper/XML 访问业务表，不直接使用 `JdbcTemplate`、`DataSource` 或 JDBC API；Spring Authorization Server 等框架要求的 JDBC Repository 不受此约束影响。
- 单表简单用例可由 Service 依赖对应 Mapper；需要组合多个 Mapper 的用例通过按业务域划分的 Repository 聚合访问。Repository 封装查询条件、分页和写入；禁止使用 `SELECT ... FOR UPDATE`，不保留暗示加锁的查询方法名。Service 保留业务校验、事务、异常语义和缓存失效。跨表聚合 Repository 不继承 MyBatis-Plus `IService`/`IRepository`，也不强制接口与实现类成对创建。
- Repository 可返回 MyBatis-Plus `Page<Entity>`；Service 将其转换为公共 `PageResult<DTO>`。分页类型只用于后端内部，不进入 HTTP API 契约。完整边界见 [后端持久化分层约定](../../../docs/architecture/backend-persistence.md)。
- 请求/响应模型放在 `dto.<业务域>`，业务异常和错误码放在 `exception.<业务域>`；跨业务域的既有认证与 OAuth2 代码沿用当前包结构。
- 认证流程专用类保留在 `authentication`，OAuth2 协议实现保留在 `oauth2`。调整既有包结构时，仅迁移对应职责代码并同步更新包扫描与引用，不做无关的大范围重构。

## 通用实施流程

1. 确定范围、依赖与可执行验收场景。新功能使用现有技术栈，组件版本以当前 POM/BOM 为准，遇到版本或协议兼容性问题核对对应版本官方资料。
2. 先读取专题架构。未确认的架构决策先讨论，确认后更新 docs/architecture/ 唯一事实来源；Skill 记录实施步骤与验收方法。
3. 自有 API 使用 common-web 的整数 code 和中文消息，HTTP 状态按公共契约区分业务、安全和系统故障。OAuth2/OIDC 按协议响应。
4. 持久化使用架构指定的数据组件。管理 API 维护审计字段、软删除、唯一约束和业务关联完整性；使用隔离联调数据并清理。
5. 执行适用构建和验证，汇报覆盖范围与缺口。遵守 AGENTS.md 的提交推送授权约定。

## 首期任务索引

| 任务 | 验收目标 | 详细流程 |
|---|---|---|
| 1 应用骨架 | reactor 构建、启动、发现文档、JWK Set | OAuth2 Skill |
| 2 存储与协议配置 | MySQL Client/Consent、Redis 授权状态、端点配置 | OAuth2 Skill |
| 3 Token 与授权流程 | PKCE、OIDC Claim/UserInfo、刷新、撤销 | OAuth2 Skill |
| 4 登录与保护 | 用户认证、验证码、锁定、Redis Session | 登录认证 Skill |
| 5 管理 API | CRUD、校验、审计、关联完整性 | 字典 Skill 或用户/角色架构专题 |

首期任务是增量范围；当前完成情况以代码和验证记录为准。

## 菜单管理维护

- 接口和字段规则以 [角色权限设计第 12 节](../../../docs/architecture/role-permission.md) 为准；菜单类型、用户群体和上级目录创建后禁止修改，编码及权限前缀允许修改。更新接口拒绝非空 parentId，省略或传 null 时保留原父节点；更新 SQL 不写 parent_id，不实现菜单移动。
- MenuManagementService 使用 MenuRepository 聚合单表 Mapper，SQL 只放 XML。树查询保留匹配节点祖先；写操作使用普通查询校验、按 ID 更新和事务，不加查询悲观锁。业务日志直接打印，不绑定事务回调；写入日志描述操作已执行，不表示事务已提交。缓存提交后失效仍按公共缓存设计执行。
- 菜单操作配置仍提交完整 actionIds，后端按差异更新：保留未变关联 ID，只插入新增操作；取消的菜单操作关联与引用它的角色操作授权在同一事务内软删除，页面可见授权保留。空数组清空操作；取消后再添加创建新关联且不恢复历史角色授权。运行时权限缓存接入后再刷新受影响角色。
- 验证菜单树、循环、用户群体隔离、唯一冲突、类型不可变、启停、子菜单和角色删除保护、操作 ID 校验与事务。可用 `-DrunExternalMenuValidation=true -Dtest=MenuExternalStorageTest -Dsurefire.failIfNoSpecifiedTests=false` 对已初始化的联调库执行回滚测试。
