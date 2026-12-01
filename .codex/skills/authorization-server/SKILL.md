---
name: authorization-server
description: 在本项目中拆分、实现或维护 Authorization Server 模块时使用；指导 Spring Security Authorization Server、认证集成和持久化实现流程。
metadata:
  short-description: Authorization Server 模块工作指南
---

# Authorization Server 工作指南

本 Skill 指导本项目 Authorization Server 模块的分析、任务拆分与实现。它记录实施方法，不替代架构决策。项目通用约束遵循仓库根目录 `AGENTS.md`。

## 职责边界

Authorization Server 负责 OAuth2/OIDC 协议服务、本地用户认证，以及架构文档分配给它的用户、客户端、角色、菜单、权限操作和字典管理 API。Gateway/BFF 的浏览器 OAuth2 Client、WebSession 和 Token Relay 属于 BFF；JWT 验证和业务 API 运行时授权属于 Resource Server。跨模块任务要先明确调用方向、接口和验收条件。

## 后端工程布局

- 仓库根目录下的 `capyjara-backend/` 是后端 Maven 父工程目录，`capyjara-backend/pom.xml` 统一管理子模块；`authorization-server`、`common-web` 及后续后端服务均为该目录的直接子模块，不再放入 `backend/` 子目录。前端等非后端工程仍位于仓库根目录。
- `common-web` 只放跨模块稳定复用的 API 响应结构与错误码契约。Authorization Server 的认证/OAuth 错误映射和其他业务域错误仍由各自模块负责；OAuth2/OIDC 协议端点不使用项目 API 响应包装。
- 新建或修改公共响应契约时，按 [Backend Common Web Skill](../backend-common-web/SKILL.md) 处理；认证业务错误码仍按认证专题和本模块实现，不迁入 `common-web`。
- 从仓库根目录使用 `-f capyjara-backend/pom.xml -pl authorization-server -am` 运行 Authorization Server reactor 命令；也可进入 `capyjara-backend/` 后直接指定 `-pl authorization-server -am`。修改或扩展工程前先检查顶层 POM 与子模块路径，保持各后端模块为 `capyjara-backend/` 的直接子模块。

## Java 包结构

- 本模块业务代码按技术层划分一级包：`controller`、`service`、`mapper`、`entity`。每层可按业务域增加子包，例如用户持久化使用 `mapper.user`、`entity.user`，字典管理使用 `controller.dictionary`、`service.dictionary`、`mapper.dictionary`、`entity.dictionary`。
- 请求/响应模型放在 `dto.<业务域>`，业务异常和错误码放在 `exception.<业务域>`；跨业务域的既有认证与 OAuth2 代码沿用当前包结构。
- 认证流程专用类保留在 `authentication`，OAuth2 协议实现保留在 `oauth2`。调整既有包结构时，仅迁移对应职责代码并同步更新包扫描与引用，不做无关的大范围重构。

## API 响应整数码迁移

整数业务码已实现。维护时联合使用 Backend Common Web Skill，并读取 [公共响应契约](../../../docs/architecture/common-web.md) 与 [认证响应定义](../../../docs/architecture/authentication.md)。

- 自有 API 使用整数 `code`，成功为 200、系统异常为 500。公共码位于 common-web，字典、用户、角色权限和认证领域错误归本模块，使用公共契约登记的独立号段。
- `AuthenticationApiErrorCode` 按认证专题定义 50001 验证码无效、50002 凭据错误、50003 锁定、50004 停用及其中文消息。认证专题是具体码值和消息的唯一来源。
- 自定义登录的上述预期失败返回 HTTP 200，data=null。账号不存在和密码错误共用凭据错误码，停用提示在凭据验证通过后返回。JSON 解析与必填字段校验失败使用公共 INVALID_REQUEST。
- 同步调整字典 Controller、MVC Advice、JSON 登录 Filter 和 Security Handler 的调用。管理 API 未认证、权限不足和 CSRF 拒绝按公共契约保留 Security 状态，OAuth2/OIDC 按协议响应。
- 验收覆盖成功 code=200、认证四种专属错误、公共参数错误、系统故障 code=500、Security 401/403 和协议响应边界，并核对会话建立、验证码消费、失败计数及锁定行为。

## 开始任务前

1. 阅读 `AGENTS.md`，遵守项目工具链、依赖、数据库、前后端边界和文档约束。
2. 根据任务读取对应的架构文档：
   - `docs/architecture/overview.md`：服务边界与工程结构。
   - `docs/architecture/authentication.md`：本地登录、验证码、失败锁定和 JSON/协议响应边界。
   - `docs/architecture/oauth2-authorization.md`：OAuth2/OIDC 客户端、Scope、Consent、Token、UserInfo、MySQL/Redis 持久化边界。
   - `docs/architecture/users.md`：用户模型与账号生命周期。
   - `docs/architecture/dictionary.md`：系统字典模型。
   - `docs/architecture/role-permission.md`：角色、菜单、权限和 Redis 授权缓存。
   - `docs/architecture/bff.md`：仅当任务影响 BFF 回调、登出或客户端 Token 使用时阅读。
3. `docs/architecture/authorization-server.md` 已是迁移索引，不再作为架构事实来源。若发现架构事实尚未记录，先讨论并更新唯一事实来源，不把业务决策复制进本 Skill。
4. 确认本次任务依赖的架构决策已经确定。若实现必须依赖尚未决定的授权、Token、Scope、Consent、密钥或存储行为，先列明选项和影响，完成设计讨论后再编码。

## 实施流程

1. 将任务拆成可独立评审的范围，例如应用骨架、协议端点、本地认证、Redis 授权存储、Token 声明或管理 API；不要把整个 AS 一次性实现。
2. 检查当前模块、依赖和配置后再修改。若服务尚未建立，按 `overview.md` 在 `capyjara-backend/` 下创建同级应用模块；不要重新引入 `backend/` 嵌套目录，也不要创建架构文档未确认的通用模块或 Starter。
3. 实现前先根据官方 Spring Cloud 兼容矩阵核对 Spring Boot、Spring Cloud、Spring Security、Spring Session 和数据组件版本。项目使用 Spring Boot 4 时，Spring Cloud 选用兼容的 2025.1.x Release Train；`2025.0.x` 对应 Spring Boot 3.5.x，不与 Boot 4 混用。锁定实际版本后再查对应 Reference、API 和示例。
4. Spring Authorization Server 已并入 Spring Security 7.x。Boot 4 项目优先采用 Spring Boot 管理的 Authorization Server starter 和 Spring Security 官方文档/示例，不引入与 Boot BOM 不一致的旧版独立授权服务依赖；若项目实际选用其他兼容版本，按该版本官方资料调整。
5. 先复现最小官方授权服务流程，再做必要适配；不要照搬示例中的旧版本依赖、服务端模板页面、演示密钥或演示存储。
6. 保持协议端点与项目自有 API 的响应边界：OAuth2/OIDC 端点遵守协议响应、重定向和错误语义；自有登录、验证码和管理 API 按架构约定返回 JSON。
7. 本地账号认证应接入 Spring Security 认证链，不在 Controller 中自行读取和比对密码。验证码、失败计数、锁定及成功后的 Security Context/Session 处理按认证专题落实。
8. 按架构文档实现持久化职责，不将不同类型状态混为一个存储：Registered Client 和 Consent 使用 MySQL JDBC 存储；OAuth2Authorization 使用项目自定义 Redis `OAuth2AuthorizationService`，替代框架 JDBC 授权状态存储；AS Session、登录保护状态及权限派生缓存分别遵循对应专题。Redis 实现细节（授权聚合状态、查找索引、序列化、TTL、授权码原子消费、撤销和并发刷新）在该任务的 Skill 工作清单中设计和验证，不将这些实现细节写入架构总览。
9. TokenSettings 从 Registered Client 数据库记录读取，不以 Java 内存配置作为生产事实来源。新增或调整 Token 有效期等策略时，更新持久化客户端配置，并验证 Authorization Server 实际使用该值。
10. 只在当前任务范围内修改代码和文档。架构事实改变时，更新其唯一事实来源 `docs/architecture/`，不要只把决定写进 Skill。
11. 完成后执行与改动相匹配的构建或验证，并汇报结果、未覆盖事项和受影响模块。除非用户明确要求，不执行 Git 提交、推送或发布。

## 首期实施拆分与开始条件

将 Authorization Server 拆成可独立评审的增量，不以单次任务实现全部功能：

1. **应用骨架与版本验证**：创建独立 Boot 应用，核对 BOM、启动配置和 Spring Security API。
   - 验收：Maven reactor 可编译打包；应用可以启动；OIDC 发现文档返回成功且包含配置的 Issuer 和 JWK URI；标准 JWK Set 端点返回可解析的公钥集合。
   - 此阶段不要求完成用户登录、客户端持久化或完整授权码流程。
2. **MySQL、Redis 与 OAuth2/OIDC 基础配置**：接入 MySQL Registered Client/Consent Repository 和 Redis `OAuth2AuthorizationService`，配置 Authorization Code + PKCE、OIDC、Refresh Token 所需协议端点与存储组件。
   - 验收：应用在所需服务可用时启动并连接对应存储；Registered Client 和 Consent 可持久化读取；授权状态可由 Redis 保存、查找和删除；发现文档公布预期协议端点；存储重启后仍保留应持久化的数据。
   - 本任务验证存储和协议基础配置，不以完成真实用户参与的端到端登录授权流程作为验收条件。
3. **Token 定制与 OAuth2 认证流程**：按 OAuth2 专题实现 `OAuth2TokenCustomizer`、共享 Access Token audience、ID Token 自定义身份 Claim 和标准 UserInfo Claim；使用真实认证主体跑通 OAuth2/OIDC 授权流程，并验证所需授权状态可经 MySQL/Redis 支持。
   - 验收：有效的 Authorization Code + PKCE 流程可完成授权码兑换；错误或缺失的 PKCE 参数按协议拒绝；授权码只能成功兑换一次；签发的 Token 包含约定 Claim 和 audience；UserInfo 返回约定的用户资料；Refresh Token 按 Registered Client 的 `TokenSettings` 生效；撤销和到期行为符合 OAuth2 专题约定。
   - 此流程依赖任务 2 的存储和客户端配置，以及认证主体；真实本地登录交互、验证码和失败锁定留在任务 4。
4. **登录、验证码与认证保护**：按认证专题接入 Spring Security 用户名/密码认证、验证码、Redis 失败锁定、Redis AS Session 和 JSON 异常处理。
   - 验收：有效凭据完成登录并建立预期 Session；错误凭据、验证码缺失/错误、达到失败阈值等场景返回约定 JSON 错误并触发对应保护；锁定在约定条件下解除；Session 可跨服务实例共享并按登出流程失效；OAuth2/OIDC 协议错误仍保持协议响应语义。
5. **业务接口 CRUD**：按用户、字典、角色、菜单和权限专题实现本任务范围内的管理 API，不混用协议端点响应处理。首期不开发 OAuth2 Client 配置管理 API；Registered Client 使用受控 SQL 管理。
   - 用户管理包括由管理员发起的密码重置；不提供首期自助找回密码，接口不得返回密码或密码哈希。
   - 系统内置字典类型和值不可修改或软删除；业务代码按字典表的 `built_in_flag` 执行保护，自定义记录仍按其管理规则维护。
   - 验收：逐项验证新增、查询、更新、删除及业务约定的恢复/状态流转；参数校验、重复标识、缺失数据和无权限请求返回约定结果；软删除记录默认不出现在正常查询中，唯一标识复用及恢复冲突符合数据库约束；管理操作正确维护公共审计字段和关联数据完整性。
   - 每个接口按其实际业务范围定义测试数据和预期响应；不要求无关资源都提供相同的 CRUD 能力。

每项任务实施前，将其验收点落实为可执行验证场景，并按场景所需层级运行构建、应用/协议测试或数据库/Redis 集成测试。执行前确认测试使用隔离数据和目标环境；外部依赖不可用时明确标记未验证项，不以编译成功代替功能验收。测试过程遵循项目测试验证约定；若尚无适用的通用约定，本 Skill 中的任务验收点作为本模块唯一的功能预期来源。

开始第 1 项前须完成实际依赖版本及其官方兼容性核对。开始第 2 项的完整可运行流程前，须确认并提供 Registered Client 数据、Token 有效期配置、Issuer 的运行环境值和签名密钥的安全注入方式；实现细节允许按环境外置，但不得靠未确认的生产默认值。用户资料字段细化、数据库迁移工具、密钥轮换和公网域名可在对应增量前完成，不阻止先做不依赖它们的应用骨架。

### Redis `OAuth2AuthorizationService` 工作清单

实现该服务时，按所选 Spring Security 版本的 `OAuth2AuthorizationService` 接口和官方 JDBC 实现核对协议调用，不照搬 JDBC 数据结构。至少覆盖：

- 按授权 ID 保存、读取和删除完整的 `OAuth2Authorization` 聚合及协议需要的属性。
- 支持协议端点按授权码、Access Token、Refresh Token、ID Token 等 Token 凭据查找所属授权；Token 索引不得导致明文凭据泄露。
- 授权码短生命周期和一次性兑换；多实例并发兑换时保证单次成功。
- Access/Refresh Token 的到期判断、撤销、登出清理和索引同步；Redis TTL 需服从架构文档中的 Token 有效期策略。
- 对象序列化需兼容 Spring Security 类型和应用升级；Redis 故障时按安全失败处理。
- 验证授权码兑换、刷新、撤销和并发请求等协议路径；记录实现依赖的 Redis 数据结构、过期与原子操作约定，供维护者复核。

当前首期实现约定：

- 授权主记录使用 `as:oauth2:authorization:<authorization-id>`；Token 查找索引使用 `as:oauth2:token-index:<sha256(type + ':' + token)>`，索引值为授权 ID，不把明文 Token 放入 Redis Key。
- 序列化值带 `capyjara-oauth2-authorization:v1:` 格式标识，并通过 Java 序列化过滤器限制反序列化类型和对象图大小。遇到未知格式或反序列化失败时拒绝读取，不降级为空授权。应用或 Spring Security 升级时必须运行旧格式兼容验证；需要改变格式时提供明确版本迁移或等待短期授权过期后切换，不能静默复用不兼容数据。
- 主记录及索引 TTL 按授权中最晚的 Token 到期时间计算；没有带到期时间的 Token 时使用 10 分钟临时授权状态 TTL。授权码一次性消费标记使用 `as:oauth2:code-consumed:<sha256(type + ':' + code)>`，其写入通过 Redis Lua `SET NX EX` 与授权记录/索引更新原子执行。
- 首期 Refresh Token 不轮换。后续若改变 Refresh Token 轮换策略，必须重新检查授权码重放判断逻辑及并发刷新行为，并补充并发集成验证。

### Redis Session Jackson 序列化工作清单

Authorization Server 的 Spring Session Redis 属性使用 Jackson 3 JSON 序列化和反序列化。实现及维护时遵循：

- 通过 Spring Session 约定的 `springSessionDefaultRedisSerializer` 提供 `RedisSerializer<Object>`；按项目实际 Spring Session、Spring Security 和 Jackson 版本使用兼容的 Jackson 3 API。
- 注册 Spring Security 提供的 Jackson 模块，支持 `SecurityContext`、`Authentication`、认证因子和权限对象的往返读写。不要只验证序列化成功，必须验证从 Redis 读取后能恢复可用的认证状态。
- 为 Authorization Server 自定义 `WebUserPrincipal` 提供明确、受控的 JSON 映射和反序列化。只持久化恢复认证主体和 OIDC 用户资料所需的用户 ID、账号、显示名、邮箱、启用状态和用户类型；排除明文密码及密码哈希。
- 不启用不受限的 Jackson 全局默认多态类型反序列化。类型信息仅允许 Spring Security 模块和本应用明确支持的 Session 属性类型；Redis 仍须处于可信访问边界内。
- 不兼容或迁移切换前的 JDK 序列化 Session。使用独立的版本化 namespace `capyjara:authorization-server:session:json-v1`（仍允许通过 `AUTHORIZATION_SERVER_SESSION_NAMESPACE` 外置覆盖）；切换后已有 Session 失效，用户重新登录。新版本所有实例必须使用相同 namespace 和兼容的 JSON 类型映射。
- 验收需覆盖：真实登录 Session 写入 Redis；新的 Session Repository 能读取并恢复 `SecurityContext`、`WebUserPrincipal` 和认证因子；恢复后的 Session 可继续授权流程；Session JSON 不含密码或密码哈希；多实例使用同一配置时能够读取同一 Session。确认 Redis Hash 中 Session 属性使用 JSON 内容，且登出/过期仍可清除 Session。
- 更改 JSON 属性、允许类型或 Jackson/Spring Security 版本时，先评估在线 Session 的读取兼容性，并运行 Redis Session 往返及授权流程验证；不得在反序列化失败时静默降级为匿名用户。

## 官方资料参考

优先使用与项目实际版本匹配的官方资料和示例：

- [Spring Security Authorization Server Reference](https://docs.spring.io/spring-security/reference/servlet/oauth2/authorization-server/index.html)
- [Spring Security Samples](https://github.com/spring-projects/spring-security-samples)
- [Spring Security Reference](https://docs.spring.io/spring-security/reference/)
- [Spring Session Reference](https://docs.spring.io/spring-session/reference/)
- [Spring Session Redis 序列化配置](https://docs.spring.io/spring-session/reference/configuration/redis.html)
- [Spring Security Jackson 支持](https://docs.spring.io/spring-security/reference/features/integrations/jackson.html)

Spring Authorization Server 1.x 的独立文档和示例可用于理解既有设计；目标 Boot 4/Security 7 实现以 Spring Security Authorization Server 文档为准。官方示例是理解组件组合和扩展点的起点；具体 API、默认行为和兼容版本以实现时匹配的官方文档为准。
