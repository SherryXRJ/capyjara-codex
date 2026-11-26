# BFF 与 Gateway 设计

> 状态：设计稿。Gateway 与 BFF 合并部署并采用 Spring Cloud Gateway WebFlux、浏览器采用服务端 OAuth2 Client、Token 不下发浏览器、BFF WebSession 与 Authorized Client 一并存入 Redis 的方向已确认。Cookie 属性和期限仍待实现设计确认。

本文描述浏览器管理端使用的 Backend for Frontend（BFF）流程、Spring Security / Spring Cloud Gateway 官方能力与示例参考，以及 Session 和 OAuth2 Authorized Client 的 Redis 存储方案。系统整体边界见[整体架构总览](overview.md)，本地登录流程见[认证与授权流程设计](authentication.md)。

## 1. 职责与边界

第一阶段由同一个 Gateway 服务承担 API 路由和浏览器 BFF 职责，逻辑职责区分如下：

| 职责 | 说明 |
|---|---|
| Gateway | 根据路由将请求转发至 Authorization Server、Resource Server 等服务；所有 API 仍经 Nginx 进入 Gateway。 |
| BFF | 作为 OAuth2 Client 处理浏览器授权回调、维护 BFF Session 和 Authorized Client，并以用户授权的 Access Token 调用 Resource Server。 |
| Authorization Server | 执行用户认证、OAuth2/OIDC 授权并签发 Token；登录 Session 独立于 BFF Session。 |
| Resource Server | 验证 Gateway 转发的 Bearer Access Token，并执行业务授权。 |

浏览器只持有 BFF Session Cookie，不接收 Access Token、Refresh Token 或 ID Token。移动端不使用 BFF Session，使用系统浏览器完成 Authorization Code + PKCE 后，以 Bearer Token 经 Gateway 访问 API。Gateway 必须按路由和凭证类型区分浏览器 BFF 流量与移动端 Bearer Token 流量。

## 2. 浏览器端流程

### 2.1 首次登录与授权码回调

1. 浏览器加载由 Nginx 提供的 Vue 应用，并通过 Nginx 请求 Gateway/BFF 的管理端 API。
2. BFF 根据 Session Cookie 查找自己的 Session。若当前请求是页面级登录入口且没有有效 Session，则启动 Spring Security OAuth2 Client 授权流程；若请求是 JSON API，则返回 JSON `401`，由 Vue 决定是否导航到登录流程。
3. BFF 将浏览器重定向到 Authorization Server 的标准授权端点。Authorization Server 使用自己的 Session 判断是否已登录；未登录时由同一 Vue 应用展示登录界面。登录成功后，Authorization Server 恢复授权请求并按标准协议返回授权结果。
4. Authorization Server 将授权码重定向到 BFF 注册的回调地址。回调经过 Nginx 到达 Gateway，由 Spring Security OAuth2 Login 回调处理流程校验授权请求状态并在服务端向 Token Endpoint 兑换 Token。
5. Security 建立 BFF 侧认证状态并保存 Authorized Client。BFF 建立自己的 Redis Session，通过 `HttpOnly` Cookie 向浏览器返回 Session 标识。浏览器不接触协议 Token。
6. BFF 将浏览器原始目标页面或管理端入口作为后续导航目标；回调地址与外部 Issuer 地址按部署环境配置。

```mermaid
sequenceDiagram
    participant B as 浏览器 Vue
    participant N as Nginx
    participant G as Gateway + BFF
    participant AS as Authorization Server
    participant R as Redis
    participant RS as Resource Server

    B->>N: 请求管理端页面和 API
    N->>G: 转发 API 请求
    G->>R: 根据 BFF Session Cookie 查询 Session
    alt 页面登录入口且未登录
        G-->>B: 重定向到 AS 授权流程
        B->>N: 请求 AS 授权端点
        N->>G: 转发到 AS 路由
        G->>AS: 授权请求
        AS->>R: 查询 AS Session
        AS-->>B: 未登录时导航至 Vue 登录界面
        B->>N: 提交登录请求
        N->>G: 转发到 AS
        G->>AS: Spring Security 登录认证
        AS->>R: 写入 AS Session
        AS-->>B: 恢复授权并重定向回调
        B->>N: 携带授权码请求 BFF 回调
        N->>G: 转发到 Gateway/BFF
        G->>AS: 服务端调用 Token Endpoint 兑换 Token
        AS-->>G: 返回 Token 响应
        G->>R: 保存 BFF Session 与 Authorized Client
        G-->>B: 设置 BFF Session Cookie
    else 有效 BFF Session
        G->>R: 读取 Authorized Client / Token
        G->>RS: 携带 Bearer Access Token 转发 API
        RS-->>G: 返回业务响应
        G-->>B: 返回 JSON
    end
```

图中描述逻辑交互。实际实现中，授权跳转、回调校验、授权码兑换和 Authorized Client 管理由 Spring Security OAuth2 Client 对应过滤器、Repository 和 Manager 承担；不应另外编写一套手工协议流程。

### 2.2 后续 API 请求

1. 浏览器向同源 BFF API 发送请求，自动携带 BFF Session Cookie。
2. Spring Session 恢复 BFF WebSession 和 Security Context；BFF 通过 Authorized Client Repository/Service 取得当前用户关联的 OAuth2 Authorized Client。
3. 若 Access Token 仍有效，Gateway 的 Token Relay 或 OAuth2 Client HTTP 集成将它放入下游 `Authorization: Bearer` 请求头并路由至 Resource Server。
4. 若 Access Token 已过期且存在有效 Refresh Token，OAuth2 Authorized Client Manager 按配置执行刷新并保存新授权状态；刷新失败则移除无效 Authorized Client，并让 API 返回 JSON `401`，由 Vue 重新发起登录。
5. Resource Server 验证 JWT，并按[角色与权限设计](role-permission.md)加载当前权限后处理业务请求。

API 未认证时返回 JSON `401`；只有明确的页面导航/登录入口才使用 OAuth2 重定向，避免把 API 请求重定向到 HTML 登录流程。协议端点错误继续遵循 OAuth2/OIDC 标准响应。

### 2.3 退出登录

退出时通过 Spring Security 的 OIDC RP-Initiated Logout 能力结束 Authorization Server Session，并结束 BFF Session、删除关联的 Authorized Client 状态。按整体架构已确认的策略撤销 Refresh Token，JWT Access Token 不做即时撤销，允许其在有效期内继续使用。执行登出前须取得协议登出和 Token 撤销所需的信息，再清理 Session/Authorized Client，避免提前删除后无法构造标准登出请求。浏览器完成 AS 登出后返回 Vue 应用。登出接口采用安全的非 GET 请求并纳入 CSRF 防护；具体联动顺序、失败补偿和回跳地址在实现设计中细化。

### 2.4 移动端请求边界

移动端不建立 BFF Session。移动端获得 Access Token 后仍经 Nginx 和 Gateway 访问 Resource Server，Gateway 按移动端 API 路由将 Bearer Token 转发下游。浏览器 Cookie 不应被当作移动端 API 的认证凭证，移动端 Token 也不应被写入浏览器 BFF Session。

## 3. Spring 官方实现参考

### 3.1 采用的官方组件

| 能力 | Spring 组件/配置入口 | 在本方案中的职责 |
|---|---|---|
| OAuth2/OIDC 登录和回调 | Spring Security OAuth2 Client `oauth2Login()` | 创建授权请求、处理回调、校验状态并兑换授权码。 |
| 授权客户端管理 | `ReactiveOAuth2AuthorizedClientManager` / `ReactiveOAuth2AuthorizedClientProvider`，以及 `ServerOAuth2AuthorizedClientRepository` 或 `ReactiveOAuth2AuthorizedClientService` | 保存、读取 Authorized Client，并在配置 Refresh Token Provider 后处理续期。 |
| 下游请求注入 Bearer Token | Spring Cloud Gateway `TokenRelay`，或 `ServerOAuth2AuthorizedClientExchangeFilterFunction` | 将当前用户的 Access Token 附加到受保护资源请求。 |
| Redis Session | Spring Session WebFlux `WebSession` Redis 支持 | 在多实例间共享 BFF Session、Security Context 及存放于 WebSession 的 OAuth2 状态。 |
| CSRF 与登出保护 | Spring Security WebFlux 安全配置 | 保护基于 Cookie 自动携带凭证的状态变更请求及登出请求。 |

本项目已确定采用 Spring Cloud Gateway WebFlux，必须使用 Spring Security Reactive/WebFlux 对应 API，包括 `SecurityWebFilterChain`、Reactive OAuth2 Client、`WebSession` 及 Reactive 下游客户端集成；不引入 Servlet OAuth2 Client API。具体 Spring Boot、Spring Cloud 与 Spring Security 补丁版本在实现前按官方兼容矩阵核对。

### 3.2 官方文档与示例

开始实现时以所选 Spring Boot、Spring Cloud 和 Spring Security 版本对应的官方文档与样例为基线，先复现最小 OAuth2 Login + Token Relay 行为，再按本项目需求调整：

- [Spring Security Reactive OAuth2 Client](https://docs.spring.io/spring-security/reference/reactive/oauth2/client/index.html)：Reactive OAuth2 Client 配置入口。
- [Spring Security Reactive Authorized Client](https://docs.spring.io/spring-security/reference/reactive/oauth2/client/core.html)：`ReactiveOAuth2AuthorizedClientManager`、Provider、Repository/Service 生命周期。
- [Spring Security Reactive Authorized Client Features](https://docs.spring.io/spring-security/reference/reactive/oauth2/client/authorized-clients.html)：下游 `WebClient` 附加 Token 与刷新能力。
- [Spring Cloud Gateway WebFlux Token Relay](https://docs.spring.io/spring-cloud-gateway/reference/spring-cloud-gateway-server-webflux/gatewayfilter-factories/tokenrelay-factory.html)：Gateway 路由转发 Token。
- [Spring Session WebSession Redis](https://docs.spring.io/spring-session/reference/web-session.html)：Reactive WebSession 接入 Redis。
- [Spring Security Samples](https://github.com/spring-projects/spring-security-samples)：重点参考 `reactive/webflux/java/oauth2/login` 和 `reactive/webflux/java/oauth2/webclient`。
- [Spring Cloud Samples: Gateway OAuth2 Login](https://github.com/spring-cloud-samples/sample-gateway-oauth2login)：参考 Gateway + OAuth2 Login + Resource Server 的端到端拓扑。该示例用于理解组件组合，不直接照搬其旧版本依赖、模板页面或安全配置。

官方示例用于理解 Security 过滤器链与扩展点，不意味着完全照搬默认页面、存储或安全策略。尤其要覆盖本项目的前后端 JSON 响应、登录 API 区分、Redis Session、授权客户端持久化、CSRF 和登出要求。

## 4. Redis 存储设计方向

### 4.1 存储边界

Redis 承载 BFF 的分布式 Session 和 OAuth2 临时/授权状态；MySQL 不存储 BFF Session 或运行时 Token。BFF 与 Authorization Server 的 Session 必须逻辑隔离，建议使用不同的 Session Cookie 名称、Redis Namespace/Key 前缀及必要的超时配置，避免两类 Session 混淆。具体命名和 TTL 待部署与安全专题确定。

| 数据 | 建议存储位置 | 生命周期与说明 |
|---|---|---|
| BFF Session ID 对应的 WebSession | Spring Session Redis | BFF Session 有效期间存在，登出或过期后删除。 |
| BFF Security Context | BFF WebSession | 与 BFF Session 同生命周期，供多实例恢复认证状态。 |
| OAuth2 Authorization Request（含 state 等短期状态） | Security 的 Reactive Authorization Request Repository；可使用 Session 关联实现 | 仅用于一次授权往返，成功、失败或过期后移除。 |
| OAuth2 Authorized Client（Access/Refresh Token） | 与 BFF WebSession 关联的 Reactive `ServerOAuth2AuthorizedClientRepository`，由 Spring Session Redis 持久化 | Access Token 按其 `expiresAt` 判断；Refresh Token 随 BFF Session 生命周期保存，退出或撤销后删除。Token 不返回浏览器。 |

### 4.2 Authorized Client 随 WebSession 存储

**已确认采用此方案**：使用 Reactive `ServerOAuth2AuthorizedClientRepository` 将 Authorized Client 关联到 BFF `WebSession`，再由 Spring Session Redis 持久化整个 WebSession。Security Context、OAuth2 授权请求和 Authorized Client 以 BFF Session 为生命周期边界；登出或 Session 过期时一并清理。

实现时必须核实 OAuth2 Login 保存 Authorized Client 的 Repository，与 Token Relay/下游请求使用的 Authorized Client 管理组件，能够读取同一份 Redis-backed WebSession 状态。Spring Cloud Gateway Token Relay 相关配置可能采用进程内存存储，不能依赖该默认内存状态；如默认装配未使用 WebSession Repository，需显式配置和适配，使其使用已确认的存储方案。还需验证 Spring Session Redis 对 Security Context、授权请求和 Authorized Client 对象的序列化兼容性。

BFF Session Redis 记录与 Authorization Server 的 `OAuth2Authorization` Redis 记录职责不同：前者保存客户端侧 Session 和 Authorized Client；后者保存 AS 侧授权、授权码及签发 Token 等状态。两类数据使用不同的 Redis 命名空间和各自生命周期。

无论采用哪种方案，必须保证：

- Session ID 是浏览器唯一持有的凭证；Token 不放入 Cookie、URL、Vue 状态或日志。
- Session 与 Token 关联不可被不同用户复用；退出时删除该 Session 对应的授权数据。
- Authorization Request 的 `state` 等短期数据完成回调后消费，不能长期残留。
- Access Token 过期判断使用 Token 的有效期；Refresh Token 续期成功后原子更新 Authorized Client，避免并发请求覆盖新 Token。
- 多 Gateway 实例共享 Redis 存储；Redis Key 按 BFF 命名空间隔离，不与 AS Session、权限缓存及 OAuth2 Authorization Server 状态冲突。
- 序列化格式与类版本升级兼容性需实测；Redis 故障时按安全失败处理，不绕过认证或将 Token 回退到客户端。

## 5. 待后续确定

1. BFF Session Cookie 名称、Cookie Domain/Path、`Secure`、`HttpOnly`、`SameSite`、Session 空闲超时与绝对超时。
2. BFF Session 与 AS Session 在相同公网域名下的 Cookie 命名和清除范围。
3. 页面登录入口、JSON API、静态资源、OAuth2/OIDC 协议端点及移动端 API 的路由匹配和未认证行为。
4. CSRF Token 如何提供给 Vue 并随状态变更 API 提交；Nginx 代理下的外部 Scheme/Host 与回调 URI 处理。
5. Refresh Token 有效期、并发请求同时触发刷新、刷新/撤销失败及登出补偿策略；首期不轮换 Refresh Token，具体策略见[OAuth2 / OIDC 授权服务设计](oauth2-authorization.md)。

## 6. 参考资料

- [Spring Security Reactive OAuth2 Client](https://docs.spring.io/spring-security/reference/reactive/oauth2/client/index.html)
- [Spring Security Reactive Authorized Client](https://docs.spring.io/spring-security/reference/reactive/oauth2/client/core.html)
- [Spring Cloud Gateway Token Relay](https://docs.spring.io/spring-cloud-gateway/reference/spring-cloud-gateway-server-webflux/gatewayfilter-factories/tokenrelay-factory.html)
- [Spring Session WebSession Integration](https://docs.spring.io/spring-session/reference/web-session.html)
- [Spring Security CSRF](https://docs.spring.io/spring-security/reference/reactive/exploits/csrf.html)
