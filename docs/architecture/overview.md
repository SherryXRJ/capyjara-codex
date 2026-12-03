# 整体架构总览

> 状态：讨论稿。第一阶段目标、单仓库工程划分、三服务边界、Gateway/BFF 采用 WebFlux、Nginx 公网入口、所有 API 经 Nginx 转发到 Gateway 再路由到后端服务、浏览器 BFF 模式、账号/角色/权限管理 API 归属、Web 管理用户与移动端 C 端用户属于相互隔离的用户群体、首个管理员初始化方式、Issuer 标准发现端点内外部均可访问、使用 Spring Security OIDC 流程结束双 Session、登出时撤销 Refresh Token 且 Access Token 不做即时撤销、首期 Refresh Token 不轮换、移动端 API 经 Gateway，以及管理端与登录/授权界面共用一个 Vue 应用并由 Nginx 部署已确认；具体部署域名和 Token 有效期仍待讨论。

## 1. 目标与技术基线

第一阶段完成“管理端 + 认证服务 + 一个最小受保护 API”的浏览器登录授权闭环。前后端分离，后端不使用服务端模板，前端独立采用 Vue 3 + TypeScript。

技术方向：Java 25、Spring Boot 4、Spring Cloud 2025.1.x（Oakwood）、Spring Security、Maven、MySQL、Redis、Nginx、MyBatis-Plus。Spring Cloud 2025.1.x 与 Boot 4 匹配；2025.0.x 面向 Boot 3.5.x，不用于本项目。具体服务版本按官方兼容矩阵和 BOM 在实现前核对。业务查询缓存统一采用 JetCache + Redis，公共集成由精简的 common-cache 模块提供，详见 [公共缓存设计](cache.md)。common-cache 与字典缓存已完成接入。

## 2. 系统组成

```mermaid
flowchart LR
    Browser[浏览器] --> Nginx[Nginx<br/>唯一公网入口]
    Nginx --> Web[Vue 3 前端<br/>管理端 / 登录授权界面]
    Nginx --> Gateway[Gateway / BFF]
    Gateway --> AS
    Gateway --> RS[Resource Server<br/>最小受保护 API]
    AS --> MySQL[(MySQL<br/>用户/客户端/权限等持久数据)]
    AS --> Redis[(Redis<br/>授权状态/AS Session)]
    Gateway --> Redis
    RS --> Redis
    Mobile[移动端<br/>后续接入] --> Nginx
    ExternalIdP[外部身份提供方<br/>后续接入] -.身份联邦待定.-> AS
```

| 组件 | 职责 |
|---|---|
| Nginx | 唯一公网入口，提供 Vue 静态资源，并将所有 API 请求转发到 Gateway |
| Gateway / BFF | 基于 Spring Cloud Gateway WebFlux 的统一 API 网关；按路由转发到 Authorization Server、Resource Server 等服务，浏览器流量由 BFF Session 和服务端 Token 管理 |
| Authorization Server | 用户认证、OAuth2/OIDC 授权及 Token 签发；提供用户、角色和权限管理 API |
| Resource Server | 提供受保护的业务 API，验证 Access Token 并按用户权限执行访问控制 |
| MySQL / Redis | 分别承载持久业务数据和需要共享/过期的授权、会话及权限状态；具体数据模型见专题设计 |

三个 Java 服务独立部署，服务地址不直接暴露公网。管理端与登录/授权交互界面属于同一个 Vue 应用，由 Nginx 提供静态资源。所有 API 流量经 Nginx 到 Gateway，再由 Gateway 路由到目标服务；各端点的具体公网 URL、匹配规则和服务间访问路径尚未确定。

## 3. 工程结构与职责

采用单 Git 仓库管理相关工程；仓库中的 `capyjara-backend/` 是后端 Maven 父工程目录，目录内的顶层 `pom.xml` 统一管理后端子模块。前端作为独立 Vue 工程，仍位于仓库根目录。后端模块直接位于 `capyjara-backend/` 下，不再嵌套 `backend/` 目录。仓库内的模块划分与运行时服务边界对应，但同仓库不代表合并部署：三个后端应用分别构建、配置和运行。

```text
capyjara-codex/
├── capyjara-backend/                # 后端 Maven 父工程目录
│   ├── pom.xml                      # 聚合、依赖与构建插件管理
│   ├── common/                      # 公共模块聚合父工程
│   │   ├── pom.xml
│   │   ├── common-web/                  # 后端 API 公共响应与错误码契约
│   │   ├── common-core/                 # 无框架公共枚举与稳定类型
│   │   ├── common-security/             # 当前用户模型与 MVC/SecurityContext 获取
│   │   └── common-cache/                # JetCache 公共集成与提交后失效
│   ├── authorization-server/        # OAuth2/OIDC 授权与身份管理
│   ├── gateway-bff/                 # Gateway + BFF，WebFlux
│   └── resource-server/             # 最小受保护 API
├── admin-web/                      # Vue 3 + TypeScript 独立前端
├── deploy/                         # Nginx 等部署配置，具体内容后续确定
├── docs/
└── AGENTS.md
```

以上为确认后的工程布局。`capyjara-backend/pom.xml` 是 Maven 聚合父 POM，Authorization Server 位于 `capyjara-backend/authorization-server/`；后续业务服务作为该目录的直接子模块加入，公共模块集中于 common/。

| 工程 | 职责边界 | 首期范围 |
|---|---|---|
| `gateway-bff` | Spring Cloud Gateway WebFlux 路由；浏览器 OAuth2 Client、BFF WebSession、Authorized Client 和 Token Relay；区分浏览器 Cookie 与移动端 Bearer Token 请求。 | 浏览器管理端 BFF 闭环及到 AS、最小 RS 的路由。 |
| `common-cache` | JetCache 公共配置、Jackson 3 集成及事务提交后失效。 | 已用于字典缓存，后续业务缓存复用。 |
| `authorization-server` | Spring Authorization Server 协议端点和 Token 签发；本地用户认证；用户、客户端、角色、菜单、权限操作和字典管理 API。 | Web 用户登录和首个管理端授权流程；管理 API 按专题逐步实现。 |
| `resource-server` | Resource Server JWT 验证；基于用户标识从 Redis 读取权限并建立当前请求的 `Authentication`；承载受保护业务 API。 | 一个用于验证登录授权闭环的最小受保护 API。 |
| `admin-web` | 管理后台与登录/授权交互界面，共用一个 Vue 3 + TypeScript 应用，由 Nginx 部署静态文件。 | 登录、授权交互及最小管理页面。 |

`capyjara-backend/pom.xml` 是后端 Maven 聚合父 POM，负责 Spring BOM、编译基线、插件和子模块管理，不承载业务代码。业务服务与公共聚合模块 common 是该父工程的直接子模块；各公共模块继承 common/pom.xml，各服务仍按需声明具体公共模块依赖和运行配置。`common-web` 只承载跨模块的 JSON 响应和通用错误码契约，详细定义见[后端公共 Web 契约设计](common-web.md)；认证、OAuth2/OIDC 及其他业务域的错误映射仍由所属服务维护。common-cache 的职责见 [公共缓存设计](cache.md)，业务使用 JetCache 原生注解和 API。其他公共能力暂不预建大量 Starter；待端到端闭环完成、重复能力和稳定 API 边界明确后，再按真实复用需求提取，例如 Resource Server JWT 与 Redis 权限解析自动配置。业务模型和服务内部实现不因同仓库而跨服务共享。

后端业务持久化遵循 [后端持久化分层约定](backend-persistence.md)：Service 可直接使用单表 Mapper；需要组合多个 Mapper 时增加 Repository。分页结果使用 MyBatis-Plus `Page`，由 Service 转换为公共分页响应。

## 4. 第一阶段浏览器流程

1. 浏览器通过 Nginx 访问 Gateway/BFF；BFF 检查自己的应用 Session。
2. 未登录时，BFF 将浏览器重定向到 Authorization Server 的授权流程；该协议端点经 Nginx 和 Gateway 到达 AS。
3. Authorization Server 检查自己的登录 Session；需要时由同一 Vue 应用展示登录界面，认证后继续完成客户端授权。
4. Authorization Server 将授权码重定向到 BFF 的回调地址；回调请求经 Nginx 和 Gateway 到达 BFF，BFF 再在服务端兑换 Access Token 并建立自己的应用 Session。
5. 浏览器只持有 AS Session 和 BFF Session 的 Cookie 标识；Token 留在服务端并关联 BFF Session。
6. 后续浏览器请求经 Nginx 到 BFF；BFF 带 Access Token 调用 Resource Server，由 Resource Server 验证 Token 和用户权限。

AS Session 表示用户已登录认证服务；BFF Session 表示用户已登录当前管理端并关联该应用的授权状态。两者是独立会话。BFF 处理流程见 [BFF 与 Gateway 设计](bff.md)；本地账号登录流程见[认证与授权流程设计](authentication.md)。

Authorization Server 的 OAuth2/OIDC 客户端、Scope、Token 和授权状态设计见[OAuth2 / OIDC 授权服务设计](oauth2-authorization.md)。

## 5. 已确认边界

- 第一阶段包含三个独立服务：Gateway/BFF、Authorization Server、Resource Server。
- 代码采用单仓库管理，仓库中的 `capyjara-backend/` 目录内放置后端顶层 `pom.xml` 并直接管理后端 Maven 子模块（不使用 `backend/` 嵌套目录）；前端作为独立 Vue 工程留在仓库根目录，三个后端服务仍独立构建和部署。
- 后端 API 公共响应结构和错误码契约归属 `common-web`；认证和业务域错误映射由各服务负责。OAuth2/OIDC 协议响应不包装为项目 API 响应。
- Gateway 与 BFF 合并为同一个 Spring Cloud Gateway WebFlux 服务；OAuth2 Client、Session 和下游 Token Relay 使用 Reactive/WebFlux API。
- 除已确认的 `common-web` API 契约模块外，不预先创建大量通用 Starter；其他复用能力在端到端闭环验证后按需抽取。
- Nginx 是唯一公网入口。
- 所有 API 请求经 Nginx 转发到 Gateway，再由 Gateway 路由到 Authorization Server、Resource Server 等后端服务；Nginx 直接提供 Vue 静态资源。
- 浏览器使用 BFF；Access/Refresh/ID Token 不直接发送到浏览器。
- AS Session 与 BFF Session 分开；Session 和 OAuth2 授权状态使用 Redis 的方向已确认。
- 用户、角色、权限管理 API 由 Authorization Server 提供；Resource Server 不负责这些管理 API，只执行受保护业务 API 的运行时访问控制。
- Web 管理后台账号与移动端 C 端用户属于相互隔离的用户群体，不跨端复用账号；首期先实现 Web 管理用户，移动端用户后续接入。
- 首个管理员账号通过数据库初始化手动写入。
- 使用 Spring Authorization Server 的标准元数据/发现端点公布 Issuer；内外部调用方都能通过 Gateway 访问同一个规范地址。具体域名按部署环境配置。
- 用户退出管理端时，使用 Spring Security 提供的 OIDC RP-Initiated Logout 流程，同时结束 BFF Session 和 Authorization Server Session，并撤销关联的 Refresh Token；JWT Access Token 不做即时撤销，使用较短有效期并允许过期前继续有效，具体时长待定。
- 管理端与登录/授权交互界面属于同一个 Vue 应用，静态资源由 Nginx 部署提供。
- 移动端使用系统浏览器 Authorization Code + PKCE；受保护 API 请求经 Gateway 到 Resource Server，不使用浏览器 BFF Session。移动端接入不是当前浏览器闭环的实现范围。

## 6. 尚待讨论的重大事项

1. **Token 有效期与刷新边界**：Access Token 和 Refresh Token 的有效期由 Registered Client 数据库记录中的 `TokenSettings` 配置，具体时长待定；首期 Refresh Token 不轮换。并发刷新、刷新失败和撤销失败后的行为在 OAuth2 与 BFF 专题细化。

## 7. 暂缓讨论

- **运维与审计**：容器部署方式、密钥/配置管理、认证与管理操作审计、日志监控和健康检查范围。待核心认证流程和接口边界确定后再讨论。

具体部署域名与 BFF 回调 URI 在环境及客户端配置阶段确定；细粒度协议配置、Session 属性、Token Claims/期限和 OAuth2 授权状态见对应专题文档，权限查询契约与模块实现步骤后续逐项讨论，不在总览里提前固化。

当前用户公共模型、Session 接入与后续 JWT 适配边界见 [公共安全设计](common-security.md)。

公共枚举与依赖边界见 [公共核心契约](common-core.md)。
