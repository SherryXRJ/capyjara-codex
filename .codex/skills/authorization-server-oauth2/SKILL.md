---
name: authorization-server-oauth2
description: 在本项目实现或验证 OAuth2/OIDC 协议、客户端持久化、Token 定制和 Redis 授权状态时使用。
---

# OAuth2/OIDC 实施指南

## 开始前

沿用 [模块入口](../authorization-server/SKILL.md) 的公共约定。读取 [OAuth2 架构](../../../docs/architecture/oauth2-authorization.md)，影响登录主体时联合 [认证 Skill](../authorization-server-authentication/SKILL.md)，影响 BFF 回调、登出和客户端 Token 使用时读取 [BFF 专题](../../../docs/architecture/bff.md)。

## 实施边界

- 当前 Boot 4 / Security 7 的授权服务 API 以项目 BOM 与对应版本官方文档为准，避免引入旧独立 Authorization Server 依赖。调整 Spring Cloud 时按官方兼容矩阵匹配 Boot 版本。
- Registered Client、Consent 使用 MySQL JDBC；首期客户端配置使用受控 SQL，保留本地联调初始化能力。
- TokenSettings 来自客户端数据库记录。开始完整联调前确认 Client、Issuer、Token 有效期和签名密钥外部配置，演示密钥仅用于明确的本地场景。
- OAuth2/OIDC 协议端点保持标准响应、错误和重定向。自有管理 API 使用公共响应契约。
- Redis OAuth2Authorization、认证 Session、登录保护状态分别遵循各自生命周期。

## 首期任务关联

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

任务 4 的真实登录主体与 Session 按认证 Skill 联合验证，任务 5 的管理 API 按模块入口路由。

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

## 协议验收

- 授权码 + PKCE 正常兑换，缺失或错误 challenge/verifier 按协议拒绝，授权码只能兑换一次，并发兑换只有一次成功。
- Access/ID Token 的身份 Claim、audience 和有效期符合架构；UserInfo 按获准 Scope 返回用户资料。
- 验证 Refresh Token、撤销、过期、登出清理和签名公钥可用性。Token 策略变更要验证数据库配置实际生效。
- MySQL/Redis 验证使用隔离数据；外部存储不可用时报告缺口，区分内存模拟流程和真实持久化验证。

## 官方资料

- [Security Authorization Server](https://docs.spring.io/spring-security/reference/servlet/oauth2/authorization-server/index.html)
- [Security Samples](https://github.com/spring-projects/spring-security-samples)
