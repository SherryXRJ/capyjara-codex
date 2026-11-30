# OAuth2 / OIDC 授权服务设计

> 状态：设计中。本文承接 Authorization Server 的 OAuth2/OIDC 授权设计。客户端注册使用 JDBC 模型、OAuth2 授权状态使用 Redis、Access Token 使用 JWT、启用 Refresh Token、Web BFF 与移动端采用 Authorization Code 流程，以及首期使用 OIDC 标准 Scope、不定义自有 API Scope已确认。首期开放 `profile`、`email` Scope 和标准 UserInfo 端点，并采用 OIDC 标准 Claim 名称。自建认证首期使用一个 BFF `client_id`；多个 Resource Server 共用值为 `capyjara` 的 Access Token audience。TokenSettings 由 Registered Client 数据库记录持久化；首期 Refresh Token 不轮换。外部身份提供方映射作为后续扩展；具体 Token 期限和资料 Claim 仍待确认，Redis 实现细节归 Authorization Server Skill。

本文聚焦 Authorization Server 的 OAuth2/OIDC 授权、客户端、Scope、Consent、Token 和协议状态持久化。自建用户登录见[认证与授权流程设计](authentication.md)，浏览器 OAuth2 Client 及 BFF Session 见[BFF 与 Gateway 设计](bff.md)，业务角色和细粒度权限见[角色与权限设计](role-permission.md)。

## 1. 服务职责

Authorization Server 基于 Spring Authorization Server 提供标准 OAuth2/OIDC 协议端点，验证授权请求和客户端配置，结合用户认证状态完成授权，并签发 Access Token、Refresh Token 和 OIDC ID Token。协议端点保持标准请求、响应、重定向与错误语义；不将协议响应统一包装成项目 API JSON。

Issuer 通过 Spring Authorization Server 标准元数据/发现端点公布；启用 OIDC 时同时提供 OIDC Provider Configuration。内外部调用方经 Gateway 访问同一个规范 Issuer，具体域名和反向代理配置按部署环境确定。

本服务同时承载用户、角色、菜单、权限操作及字典管理 API。首期不提供 OAuth2 Client 配置管理页面或 API，客户端配置通过受控的数据库初始化/维护 SQL 管理。业务角色权限与 OAuth2 Scope 属于不同授权层次：Scope 表达某 OAuth2 客户端本次获得的协议授权范围；细粒度角色/API 权限由 Resource Server 根据用户身份从 Redis 加载，不写入 JWT。

## 2. 客户端与授权类型

| 客户端 | 类型 | 授权流程 | 首期安排 |
|---|---|---|---|
| 浏览器管理端 BFF | OAuth2 机密客户端，凭据保存在 Gateway/BFF 服务端 | Authorization Code；配置 PKCE；BFF 服务端兑换并持有 Token | 自建认证首期分配一个 `client_id` |
| 移动端 | OAuth2 公共客户端，不配置 `client_secret` | 系统浏览器 Authorization Code + PKCE | 后续接入，首期保留设计 |
| 开放平台/机器客户端 | OAuth2 机密客户端 | `client_credentials` | 首期暂缓，保留扩展空间 |

客户端注册信息、获准的授权类型、回调地址、允许请求的 Scope、Consent 策略及 TokenSettings 存入 MySQL。数据库中的 Spring Authorization Server Registered Client 记录作为客户端配置的持久化事实来源；Authorization Server 使用 `JdbcRegisteredClientRepository` 从表中读取，不把生产配置仅定义在 Java 内存中的 `InMemoryRegisteredClientRepository`。Access/Refresh Token 的有效期及 Refresh Token 复用策略通过 `TokenSettings` 配置并持久化在框架客户端表的 Token Settings 字段中；后续调整应通过受控 SQL 更新该数据库配置。框架表本身不提供管理页面；首期明确不开发客户端配置管理 API。数据库 Schema 的迁移和初始化方式见第 8 节待讨论事项。

## 3. Scope 与 Consent

OAuth2 Scope 与系统角色、菜单权限、`@PreAuthorize` 使用的业务权限码相互独立。客户端请求的 Scope 必须受其 Registered Client 配置限制；用户 Consent 不能扩大客户端已获准申请的范围。

首期只配置 OIDC 标准 Scope，不定义 `admin-api`、`client-api` 等自有 API Scope，也不把 `sys:user:read` 等细粒度业务权限码转换成 Scope。OIDC 请求必须包含 `openid`；首期同时开放 `profile` 和 `email`，用于按授权范围请求标准用户资料声明。`address`、`phone` 等 Scope 暂不开放。启用 Refresh Token 本身不代表必须请求 `offline_access`。

首期 Resource Server 通过 JWT 的资源受众、用户身份及 Redis 中的当前角色权限执行访问控制，不依赖自定义 API Scope。若未来不同 OAuth2 客户端需要按 API 类别划分授权范围，再单独设计并注册自有 Scope。

已确认的 Consent 策略为：一方自有客户端可配置为免交互确认；第三方客户端需向用户展示本次请求的 Scope 并由用户同意或拒绝。Consent 记录存 MySQL，与 Redis 中的短期授权流程状态分开。第三方客户端注册/准入及 Consent 界面在开放平台接入前细化。

Consent 处理的是客户端请求的 OAuth2 Scope，不是管理员对客户端接入资质的上架审批，也不是逐项审核用户的角色或业务权限。客户端准入审核如未来需要，应作为独立管理流程。

## 4. Authorization Code 授权流程

```mermaid
sequenceDiagram
    participant B as 浏览器 Vue
    participant G as Gateway / BFF OAuth2 Client
    participant AS as Authorization Server
    participant S as AS Redis Session
    participant D as MySQL 客户端与 Consent
    participant R as Redis OAuth2Authorization
    participant RS as Resource Server

    B->>G: 发起管理端 API 请求
    G-->>B: 无 BFF Session 时发起 OAuth2 授权重定向
    B->>AS: authorization request（client_id、scope、state、PKCE）
    AS->>D: 校验 Registered Client、回调地址及允许的 Scope
    AS->>S: 检查 AS 登录 Session
    opt 用户未登录
        AS-->>B: 导航至 Vue 登录界面
        B->>AS: 提交账密与验证码
        AS->>S: 登录成功后建立 AS Session
    end
    opt 客户端需要 Consent
        AS->>D: 读取/保存用户对客户端 Scope 的 Consent
    end
    AS->>R: 保存授权码及 OAuth2Authorization 状态
    AS-->>B: 通过回调地址返回一次性 authorization code
    B->>G: 回调携带 code 和 state
    G->>AS: 服务端携带 code 与 PKCE verifier 请求 Token Endpoint
    AS->>R: 原子读取并消费授权码、保存 Token 状态
    AS-->>G: Access Token（JWT）、Refresh Token；OIDC 请求另含 ID Token
    G->>G: 将 Authorized Client 关联到 BFF WebSession
    G-->>B: 设置 BFF Session Cookie，不向浏览器返回 Token
    G->>RS: 后续 API 请求携带 Bearer Access Token
    RS->>RS: 验证 Token 的签名、签发者、资源受众及有效期，并按用户从 Redis 加载细粒度权限
```

AS 登录 Session 与 BFF Session 是两个独立会话。用户认证细节见[认证文档](authentication.md)；BFF Session 和 Authorized Client 一并存入 Redis 的设计见[BFF 文档](bff.md)。

### OAuth2 与 OIDC 的关系

OAuth2 Authorization Code 流程授予客户端访问受保护资源的授权。OIDC 在 OAuth2 之上增加用户身份认证语义：授权请求包含 `openid` Scope 时，AS 除 OAuth2 Token 外还签发 ID Token。BFF 作为 OIDC Client 验证 ID Token；Resource Server 使用 Access Token 访问 API，不能将 ID Token 当作 API Bearer Token。

## 5. Token 内容与用途

### 5.1 Access Token

Access Token 使用 JWT。已确认 JWT 不携带角色、菜单权限、细粒度 API 权限或用户/角色状态；Resource Server 使用用户标识查询 Redis 中的当前授权数据。`sub` 使用带用户类型前缀的稳定标识，例如 `web:123`、`client:123`，避免 WEB 与 CLIENT 两类用户的自增 ID 冲突；同时单独签发 `user_id` 和 `user_type`，供 Resource Server 直接读取。通过 `OAuth2TokenCustomizer<JwtEncodingContext>` 定制这些声明。

Access Token 还需包含验证签发者、受众、有效期和本次授权范围所需的协议声明，例如 `iss`、`sub`、`aud`、`iat`、`exp` 及获准的 Scope。`aud` 由 Authorization Server 在签发 JWT 时写入，Resource Server 收到 Token 后校验它是否包含本服务接受的受众。自建认证首期由一个 BFF `client_id` 发起授权；Access Token 的 `aud` 使用面向本系统 API 的共享值，暂定为 `capyjara`，多个 Resource Server 均校验该 audience。该 audience 与 OAuth2 `client_id` 语义不同，但字符串不要求必须不同；首期按客户端标识和 API 受众分别配置、校验。后续若 Resource Server 的信任边界需要隔离，再拆分 audience。角色权限从 Redis 加载的设计见[角色与权限设计](role-permission.md)。

AS 使用非对称密钥签名 JWT，并通过标准 JWK Set 能力发布验签所需公钥。首期密钥按环境隔离配置提供，后续计划迁移到配置中心或集中密钥管理；密钥安全注入、轮换和 JWK 发布策略在实现前细化。

### 5.2 ID Token 与 UserInfo

ID Token 是 OIDC Client 用来验证用户身份认证结果的 Token。它面向 OIDC Client，不用于调用业务 API。ID Token 的 `aud` 对应接收它的 OAuth2 Client `client_id`；ID Token 包含 OIDC 要求的标准声明，`sub` 使用与 Access Token 相同的带用户类型前缀稳定标识，并额外包含自定义 Claim `user_id`、`user_type`。首期开放标准 UserInfo Endpoint，使用 Access Token 保护，并仅返回本次授权 Scope 允许的标准化用户信息：`profile` Scope 返回 `name`（映射本地 `display_name`），`email` Scope 返回 `email`。首期 ID Token 自定义资料声明仅包含 `user_id`、`user_type`，不复制 `name` 或 `email`。

### 5.3 Refresh Token

Refresh Token 首期启用，并与 OAuth2 授权状态一同存入 Redis。BFF 服务端保存用户的 Authorized Client；WebFlux BFF 可通过 Spring Security Reactive OAuth2 Client 在需要调用 Resource Server 时检查 Access Token，并在 Access Token 过期且 Refresh Token 可用时按需刷新。该流程不等同于后台定时主动刷新。Access Token 和 Refresh Token 的有效期通过 Spring Authorization Server `TokenSettings` 配置。首期不轮换 Refresh Token，成功刷新 Access Token 后继续复用当前 Refresh Token（`reuseRefreshTokens=true`）；Refresh Token 到达自身有效期后不再可用。Redis TTL 用于清理已过期授权状态，并需与 Refresh Token 有效期协调；Redis TTL 不替代授权状态中的 Token 到期校验。用户退出时撤销关联 Refresh Token；JWT Access Token 不做即时撤销，允许在自身有效期内继续有效，具体有效期待定。并发刷新协调、重放检测、刷新失败后的重新认证行为及撤销粒度仍待确定。登出端到端流程见[BFF 文档](bff.md)。

## 6. 持久化边界

| 数据 | 存储 | 设计说明 |
|---|---|---|
| 用户账号及角色/权限业务数据 | MySQL | 由 Authorization Server 管理，业务表遵循项目数据库约束。 |
| Registered Client | MySQL | 使用 Spring Authorization Server JDBC Repository 和框架默认 Schema，作为客户端配置的持久化事实来源；TokenSettings 包含 Token 有效期与 Refresh Token 复用策略。 |
| OAuth2 Authorization Consent | MySQL | 与授权码等短期状态分开持久化；优先评估 Spring Authorization Server JDBC Consent Repository/Schema。 |
| OAuth2Authorization（授权码、授权主体、Scope、Token 和授权流程关联状态） | Redis | 由项目自定义 Redis `OAuth2AuthorizationService` 持久化，替代 Spring Authorization Server 默认 JDBC 授权状态方案；实现流程和数据结构细节见 Authorization Server Skill。 |
| Authorization Server 登录 Session | Redis | 使用 Spring Session Redis；与 BFF Session 独立，Cookie 和 Redis Namespace/Key 前缀隔离。 |
| 登录失败计数、账号锁定、验证码 | Redis | 按认证专题定义的生命周期过期、消费或撤销，不使用业务表软删除。 |
| Resource Server 当前用户角色/权限派生缓存 | Redis | 由角色权限设计定义；和 AS OAuth2Authorization 状态分开命名、维护。 |

### OAuth2 授权状态存储边界

Spring Authorization Server 提供 JDBC 授权状态实现；本项目首期改为 Redis 实现，不使用其 JDBC `OAuth2AuthorizationService`。自定义 Redis `OAuth2AuthorizationService` 负责满足授权码、Token 刷新、撤销等协议流程对授权状态的读写需求。键结构、索引、序列化、TTL、原子操作和并发处理属于实现流程，放在 [Authorization Server Skill](../../.codex/skills/authorization-server/SKILL.md) 中维护。

## 7. 外部身份提供方扩展

未来接入外部 OIDC Provider（例如微信、GitHub）时，以经过验证的 `issuer + subject` 作为外部身份关联键并映射到本地用户。外部 Provider 的 OAuth 客户端凭据用于本系统向 Provider 发起登录，不等同于本系统发给 BFF 的 `client_id`，也不改变本系统 API 的 Access Token audience。Spring Security OAuth2/OIDC Login 可用于处理外部 Provider 的协议登录并通过 `OAuth2UserService`/`OidcUserService` 扩展本地身份映射；账号查找、绑定规则及外部认证结果如何接回 Spring Authorization Server 授权流程仍需应用层适配，不视为框架自动完成。外部登录成功后由本系统 Authorization Server 建立本地授权流程并签发本系统 Token，不能将外部 Provider 面向其自身 API 的 Access Token 当作本系统 API Token。此项属于后续扩展，首期不实现。不得仅凭邮箱或用户名自动合并账号；首次登录未匹配本地用户时的处理、用户主动绑定/解绑流程，在外部身份接入阶段另行设计。

## 8. 待讨论与实现前确认

1. **OIDC 用户资料实现细节**：首期支持的 UserInfo Claim 已收敛为 `profile` Scope 下的 `name` 和 `email` Scope 下的 `email`；ID Token 自定义身份 Claim 为 `user_id`、`user_type`；首期不定义自有 API Scope。
2. **Token 生命周期与刷新策略**：已确定 Token 有效期由 Registered Client 数据库中的 `TokenSettings` 配置、BFF 由 Spring Security Reactive OAuth2 Client 按需刷新、首期不轮换 Refresh Token；部署环境有效期、并发刷新协调、刷新失败后的重新认证行为和撤销语义待确认。本地开发客户端默认使用 Access Token 10 分钟、Refresh Token 14 天。OAuth2Authorization Redis TTL 和索引实现归 Authorization Server Skill。
3. **数据库 Schema 初始化**：首期采用手工 SQL 脚本管理项目业务表，以及 Spring Authorization Server 所需的 Registered Client 和 Consent JDBC Schema；OAuth2Authorization 状态存 Redis。框架表脚本以项目锁定的 Spring Security 版本所提供的官方 Schema 为基准，升级 Spring Security 时核对并按需调整脚本。后续若手工维护成本上升，再单独评估迁移工具。
4. **签名密钥策略**：本地开发使用外置 PKCS#12 文件并从本地环境配置读取路径和密码；部署环境的密钥注入、轮换和 JWK 发布维护策略仍待确定。按环境隔离配置已确定，密钥不得提交至版本库。
5. **Issuer 公网地址**：使用 Spring Authorization Server 标准元数据/发现端点；内外部调用方通过 Gateway 访问同一规范 Issuer。实际域名及反向代理下的地址配置按环境确定。

工程版本使用 Java 25、Spring Boot 4 和兼容的 Spring Cloud 2025.1.x Release Train；Authorization Server 能力使用 Spring Security 7.x 对应版本。实际补丁版本及数据库/Redis 组件按对应 BOM 和官方兼容资料在实现前核对。

## 9. 官方参考

- [Spring Security Authorization Server Reference](https://docs.spring.io/spring-security/reference/servlet/oauth2/authorization-server/index.html)
- [Spring Authorization Server 1.x Core Model / Components](https://docs.spring.io/spring-authorization-server/reference/core-model-components.html)
- [Spring Authorization Server 1.x Protocol Endpoints](https://docs.spring.io/spring-authorization-server/reference/protocol-endpoints.html)
- [Spring Security OAuth2 Login](https://docs.spring.io/spring-security/reference/servlet/oauth2/login/index.html)
- [Spring Security Samples](https://github.com/spring-projects/spring-security-samples)
