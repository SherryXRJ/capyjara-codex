# 后端公共 Web 契约设计

> 状态：首期契约已确认。本文是 `capyjara-backend/common-web` 公共响应结构和错误码契约的唯一事实来源；模块职责边界见[整体架构总览](overview.md)，实施流程见 [Backend Common Web Skill](../../.codex/skills/backend-common-web/SKILL.md)。

## 1. 模块定位

`common-web` 是后端 Maven 子模块，为多个服务提供最小、稳定的 HTTP API 响应契约。业务服务依赖该模块；该模块不依赖具体业务模块，也不承载 Controller、Service、业务模型、持久化或协议适配。

模块保持与 Servlet 和 Reactive Web 栈解耦，不包含依赖 `HttpServletResponse` 的写入器。各服务的 MVC、Security Filter 或 WebFlux 适配器负责将公共响应 DTO 写入 HTTP 响应。

## 2. JSON 响应结构

项目自有 HTTP API 统一返回以下结构：

```json
{
  "code": "OK",
  "message": "Success",
  "data": {}
}
```

- `code` 是稳定的机器可读编码。成功使用 `OK`。
- `message` 是简短的响应说明。默认成功消息为 `Success`；错误消息由对应错误码提供。
- `data` 承载业务结果。错误响应中为 `null`；成功但无结果时也为 `null`。
- 登录、验证码和 CSRF 等 API 的业务数据均放在 `data` 中。登录的 `continueUrl`（若存在）也属于登录结果数据。
- HTTP 状态码仍由 HTTP 响应承载，不能只依赖 JSON `code`。

响应由 `ApiResponse<T>` 表达。OAuth2/OIDC 协议端点不使用此结构，继续遵守标准协议响应、重定向和错误语义。

## 3. 错误码边界

`ApiErrorCode` 定义稳定错误码、HTTP 状态码和默认消息。`CommonApiErrorCode` 只包含多个服务共享的通用错误：

| 错误码 | HTTP 状态 | 用途 |
|---|---:|---|
| `UNAUTHENTICATED` | 401 | API 请求未认证 |
| `ACCESS_DENIED` | 403 | API 请求已认证但无权访问 |
| `INVALID_REQUEST` | 400 | API 请求格式错误或参数校验失败 |
| `INTERNAL_ERROR` | 500 | API 发生未预期的服务端错误 |

业务模块在本模块定义自己的错误码枚举并实现 `ApiErrorCode`。当前 Authorization Server 的验证码错误、账号密码错误和账号锁定码属于认证域，留在 Authorization Server。随着其他模块出现真实共享错误后再扩展 `CommonApiErrorCode`，不将单模块错误提前放入公共枚举。

## 4. API 异常处理边界

- 各服务的 MVC `@RestControllerAdvice` 将进入 Controller 调用阶段的请求错误、业务异常和未预期异常转换为 `ApiResponse`，并设置与错误码对应的 HTTP 状态。
- 请求格式错误和参数校验失败使用 `INVALID_REQUEST`；未预期异常统一返回 `INTERNAL_ERROR`，不向客户端暴露异常类名、内部消息、堆栈、SQL 或基础设施细节。服务端记录异常用于排查，但日志不应包含密码、令牌等敏感请求数据。
- 认证和授权过滤器发生的错误由 Spring Security 的 `AuthenticationEntryPoint`、`AccessDeniedHandler` 或认证 Filter Handler 转换，MVC Advice 不负责过滤器链阶段。
- OAuth2/OIDC 协议端点的异常由协议实现按标准处理，不映射为项目 API 错误码或响应结构。

## 5. 依赖和兼容

- `common-web` 当前不依赖 Spring MVC、Spring Security、Jackson、数据库、Redis 或业务模块；它只定义 Java 响应 DTO 和错误码契约。
- 需要 MVC、Security Filter 或 WebFlux 序列化的服务使用自身框架的响应机制，避免公共模块与某种 Web 栈绑定。
- 公共响应字段、错误码和状态映射属于跨服务 API 契约。修改前检查所有消费者，并执行包含 `common-web` 与消费者的 Maven reactor 构建和适用验证。
