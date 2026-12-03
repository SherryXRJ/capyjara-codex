---
name: authorization-server-authentication
description: 在本项目实现或验证 JSON 登录、验证码、失败锁定、CSRF、Redis Session 和认证错误响应时使用。
---

# 本地登录认证实施指南

## 开始前

沿用 [模块入口](../authorization-server/SKILL.md) 的公共约定。读取 [认证架构](../../../docs/architecture/authentication.md)、[用户模型](../../../docs/architecture/users.md) 和 [公共响应契约](../../../docs/architecture/common-web.md)。影响授权流程时联合 [OAuth2 Skill](../authorization-server-oauth2/SKILL.md)。

## 实施工作清单

- 无需注入时，使用 common-security 的 SecurityUtils.requireLoginUser() / findLoginUser()；需要限定 Web 管理用户时直接使用 requireWebLoginUser()，不在各 Service 重复封装当前用户读取和 WEB 判断。Provider 与 Controller 注解复用该解析逻辑，数据归属与操作权限继续由业务校验。入口及异常语义以 [公共安全设计](../../../docs/architecture/common-security.md) 为准。

- 当前用户接入遵循 [公共安全设计](../../../docs/architecture/common-security.md)。Controller 使用 @CurrentLoginUser LoginUser，其他组件注入 CurrentLoginUserProvider。WebUserPrincipal 通过 LoginUserPrincipal 适配，不把密码带入公共模型；权限数据落地前集合为空。身份解析改动验证未登录 401、Session 恢复、注解与 Provider 一致性，保持现有 Redis JSON 契约。

- 本地账号认证接入 Spring Security 认证链，用户持久化使用现有 MyBatis-Plus Mapper，密码按认证专题使用 BCrypt。
- JSON 登录校验、PNG 算术验证码、一次性消费、TTL、失败计数与锁定按认证专题执行。验证码错误不计入密码错误次数，停用账号提示在凭据验证后返回。
- 维护成功后的 SecurityContext、Session ID 更新、保存授权请求继续地址及登出清理。
- 使用 AuthenticationApiErrorCodeEnum 的认证专属号段，码值和中文提示以认证专题为准。预期登录失败返回 HTTP 200；请求格式错误使用公共码；基础设施故障映射系统错误。
- MVC Advice、AuthenticationEntryPoint、AccessDeniedHandler 和登录 Filter Handler 各处理所属阶段。Security 未认证、权限及 CSRF 拒绝按公共契约保留 HTTP 状态，协议响应按 OAuth2 Skill 联合检查。

### Redis Session Jackson 序列化工作清单

Authorization Server 的 Spring Session Redis 属性使用 Jackson 3 JSON 序列化和反序列化。实现及维护时遵循：

- 通过 Spring Session 约定的 `springSessionDefaultRedisSerializer` 提供 `RedisSerializer<Object>`；按项目实际 Spring Session、Spring Security 和 Jackson 版本使用兼容的 Jackson 3 API。
- 注册 Spring Security 提供的 Jackson 模块，支持 `SecurityContext`、`Authentication`、认证因子和权限对象的往返读写。不要只验证序列化成功，必须验证从 Redis 读取后能恢复可用的认证状态。
- 为 Authorization Server 自定义 `WebUserPrincipal` 提供明确、受控的 JSON 映射和反序列化。只持久化恢复认证主体和 OIDC 用户资料所需的用户 ID、账号、显示名、邮箱、启用状态和用户类型；排除明文密码及密码哈希。
- 不启用不受限的 Jackson 全局默认多态类型反序列化。类型信息仅允许 Spring Security 模块和本应用明确支持的 Session 属性类型；Redis 仍须处于可信访问边界内。
- 不兼容或迁移切换前的 JDK 序列化 Session。使用独立的版本化 namespace `capyjara:authorization-server:session:json-v1`（仍允许通过 `AUTHORIZATION_SERVER_SESSION_NAMESPACE` 外置覆盖）；切换后已有 Session 失效，用户重新登录。新版本所有实例必须使用相同 namespace 和兼容的 JSON 类型映射。
- 验收需覆盖：真实登录 Session 写入 Redis；新的 Session Repository 能读取并恢复 `SecurityContext`、`WebUserPrincipal` 和认证因子；恢复后的 Session 可继续授权流程；Session JSON 不含密码或密码哈希；多实例使用同一配置时能够读取同一 Session。确认 Redis Hash 中 Session 属性使用 JSON 内容，且登出/过期仍可清除 Session。
- 更改 JSON 属性、允许类型或 Jackson/Spring Security 版本时，先评估在线 Session 的读取兼容性，并运行 Redis Session 往返及授权流程验证；不得在反序列化失败时静默降级为匿名用户。

## 验收场景

- 登录成功返回整数 code=200 并建立 Session，可继续原授权流程。
- 验证码缺失、错误、过期、重复消费；错误凭据、未知账号、锁定、停用账号；请求格式及必填字段错误均符合契约。
- 核对失败计数、成功清理、锁定期限、Session 登出与过期。
- 覆盖 Security 401/403、CSRF 拒绝、数据库或 Redis 故障的系统响应，并验证响应无密码、哈希或内部异常详情。
- 集成验证读取真实 MySQL 用户并写入、恢复 Redis Session，联合 OAuth2 流程验证恢复主体可用性。

## 官方资料

- [Spring Security](https://docs.spring.io/spring-security/reference/)
- [Session Redis 序列化](https://docs.spring.io/spring-session/reference/configuration/redis.html)
- [Security Jackson 支持](https://docs.spring.io/spring-security/reference/features/integrations/jackson.html)
