
# 认证与授权流程设计

当前用户公共模型、注解与 Provider 接入方式以 [公共安全设计](common-security.md) 为准。Authorization Server 复用现有 Session principal；角色授权功能落地前不增加字典方法权限注解。

> 状态：设计中。本文记录已讨论确认的认证流程和 Security 异常响应边界。后续认证设计在本文继续；OAuth2/OIDC 协议授权见[OAuth2 / OIDC 授权服务设计](oauth2-authorization.md)，角色、菜单、操作的数据模型见[角色与权限设计](role-permission.md)。

## 1. 范围

本文描述本地账号登录如何接入 Spring Security、验证码和登录失败锁定如何与认证链配合，以及项目 API 与 OAuth2/OIDC 原生协议端点的响应边界。OAuth2/OIDC 授权流程见对应专题。

首期实现采用 BCrypt 密码哈希。授权请求未登录时重定向到外置配置的 Vue 登录页（本地默认 `http://localhost:5173/login`）。登录接口为 JSON `POST /api/auth/login`，字段为 `account`、`password`、`captchaId`、`captchaCode`；验证码接口路径为 `GET /api/auth/captcha`，返回验证码标识和 PNG data URI。验证码是两个 1 至 9 的个位数加减算术题，减法保证结果非负；JDK `BufferedImage` 负责绘图，不引入第三方验证码库。答案一次性消费，Redis TTL 默认 5 分钟且可由配置覆盖。验证码错误不计入密码失败次数。登录成功建立 Redis HttpSession；若此前存在授权请求，JSON 登录成功响应在 `data.continueUrl` 携带其继续地址。`POST /api/auth/logout` 失效当前 Session 并返回 JSON。浏览器客户端先调用 `GET /api/auth/csrf` 获取 CSRF Token，并在登录和登出请求中提交。项目自有 API 响应使用公共 `ApiResponse` 结构，协议端点除外，具体格式见[后端公共 Web 契约设计](common-web.md)。

## 2. 登录认证流程

登录认证必须经过 Spring Security 的认证流程。Security Filter 接收登录请求并构造认证请求，验证码校验通过后交给 `AuthenticationManager`，由对应的 `AuthenticationProvider` 完成账号密码认证。业务 Controller 不自行读取并校验密码。

```mermaid
sequenceDiagram
    participant B as 浏览器 Vue
    participant AS as Authorization Server
    participant F as Spring Security Filter
    participant R as Redis
    participant AM as AuthenticationManager
    participant AP as AuthenticationProvider
    participant DB as MySQL

    B->>AS: 发起 OAuth2 授权请求
    AS-->>B: 未登录时引导到 Vue 登录页
    B->>AS: 请求验证码
    AS->>R: 保存验证码及有效期
    AS-->>B: 返回验证码内容及标识
    B->>AS: 提交账号、密码、验证码
    AS->>F: 登录认证请求
    F->>R: 校验并消费验证码
    alt 验证码无效
        R-->>F: 校验失败
        F-->>B: JSON 登录错误
    else 验证码有效
        F->>AM: 提交账号密码认证请求
        AM->>AP: 委托账号密码认证
        AP->>R: 检查账号是否处于锁定状态
        AP->>DB: 加载用户和账号状态
        AP->>AP: 校验账号状态与密码
        alt 认证成功
            AP-->>F: 返回已认证 Authentication
            F->>R: 清除连续失败计数
            F->>R: 保存 SecurityContext / AS Session
            AS-->>B: 恢复原授权请求并继续 OAuth2/OIDC 流程
        else 密码错误
            AP-->>F: 认证失败
            F->>R: 连续失败计数加一
            opt 达到 5 次
                F->>R: 锁定账号 30 分钟
            end
            F-->>B: JSON 登录错误
        end
    end
```

### 2.1 验证码与失败锁定

- 验证码答案存入 Redis，校验成功或失败后均消费，默认有效期 5 分钟且可由配置覆盖；响应携带验证码标识及 PNG data URI。
- 验证码错误不计入账号密码连续失败次数；验证码自身的频率限制另行处理。
- 密码认证失败后通过 Redis 原子计数；连续失败达到 5 次时锁定账号 30 分钟。阈值和锁定时长可由配置覆盖。
- 成功认证后清除连续失败计数。
- 账号启用状态和 Redis 锁定状态均须在认证阶段校验。

### 2.2 登录成功后的处理

认证成功后由 Spring Security 建立已认证的 `Authentication` 和 Security Context，并保存到 Authorization Server 的 Redis Session。随后继续原始 OAuth2/OIDC 授权请求；登录接口本身不自行签发 Token。Authorization Code、PKCE、BFF Session 等协议和客户端流程遵循对应专题约定。

首期 Session 超时时长默认 30 分钟，可配置。登出使用带 CSRF Token 的 `POST /api/auth/logout`，销毁当前 Session 并返回 JSON；登出不代表 OAuth2 Access Token 已撤销。

认证成功的 `Authentication` 需包含 Spring Security `FactorGrantedAuthority` 记录的认证因子及其 `issuedAt`。Spring Security 7 的 OIDC ID Token 生成会用该时间生成 `auth_time`；自定义认证提供器若遗漏该认证因子，OIDC Token 生成将失败。首期用户名密码认证应记录密码因子；验证码用于自动化攻击防护，不单独视为用户身份认证因子。

## 3. JSON 响应边界

前后端分离项目自有的登录、验证码和业务 API 使用 JSON 响应。Security 异常按所处环节分别处理：

- 登录认证失败由 `AuthenticationFailureHandler` 返回 JSON。
- 未认证 API 请求由 `AuthenticationEntryPoint` 返回 JSON `401`。
- 已认证但权限不足的 API 请求由 `AccessDeniedHandler` 返回 JSON `403`。
- 进入 Spring MVC Controller 后的请求格式错误、参数校验失败和应用异常由统一的 `@RestControllerAdvice` 处理；未知异常返回通用 `500`，客户端不接收内部异常信息。
- `@RestControllerAdvice` 不处理 Spring Security Filter 链阶段的异常；该阶段继续使用 Security 的认证入口、拒绝访问处理器和登录 Filter Handler。
- Authorization Server 自有 API 响应的详细字段、通用错误码及 HTTP 状态由[后端公共 Web 契约设计](common-web.md)定义。

自有 API 响应的 `code` 使用整数。成功返回 HTTP 200 / JSON `code=200`，用户基本资料和可选的 `continueUrl` 位于 `data`。验证码接口的 `captchaId`、PNG `imageData` 和 CSRF Token 对象也位于各自响应的 `data` 中。登录 JSON 格式错误、必填字段缺失使用公共 `INVALID_REQUEST=10001`，HTTP 状态为 200。数据库或 Redis 故障等未预期异常使用公共 `INTERNAL_ERROR=500`，HTTP 状态为 500 或适用的 5xx。

自定义登录失败使用认证模块的 `AuthenticationApiErrorCodeEnum`，预留独立号段 `50000–59999`。以下结果统一返回 HTTP 200，`data=null`。

| Code | 枚举名称 | 默认 message | 场景 |
|---|---|---|---|
| 50001 | CAPTCHA_INVALID | 验证码错误或已过期，请重新获取 | 验证码缺失、错误、过期或已消费 |
| 50002 | INVALID_CREDENTIALS | 账号或密码错误 | 账号不存在或密码错误 |
| 50003 | ACCOUNT_LOCKED | 账号已锁定，请稍后重试 | 达到登录失败锁定阈值 |
| 50004 | ACCOUNT_DISABLED | 账号不可用，请联系管理员 | 凭据验证通过后账号处于停用状态 |

账号不存在与密码错误共用同一码和消息。请求字段校验失败使用公共无效请求码，验证码本身无效使用 `50001`。锁定判断保留认证保护流程，停用提示在凭据验证通过后返回。受保护 API 的未认证、权限不足和 CSRF 拒绝继续按公共契约使用 Security 的 401/403 状态。整数业务码已在公共响应和认证处理器中实现。

Security Filter 链中的异常不会由 MVC 的 `@RestControllerAdvice` 统一捕获，因此 Filter 阶段需要使用 Security 对应的失败处理器。MVC Advice 对请求解析、校验和服务端意外异常返回统一 API 响应；异常详情只记入服务端日志，不返回客户端。使用 Spring Boot 提供的 JSON 与 `ObjectMapper` 支持，不额外建立一套 Security 专属 JSON 序列化配置。若 Vue 使用 JSON 格式提交登录请求，Security 登录过滤器须按 JSON 解析认证字段。

## 4. OAuth2/OIDC 原生协议端点

Spring Authorization Server 提供的 OAuth2/OIDC 原生协议端点保持其标准响应和重定向行为，不统一改写为项目自有 JSON 错误格式。浏览器授权请求未登录时，应继续引导到 Vue 登录页面；认证成功后恢复原授权流程。协议错误响应按对应 OAuth2/OIDC 端点的规则处理。

## 5. 关联文档

- [整体架构总览](overview.md)
- [用户与账号模型](users.md)
- [角色与权限设计](role-permission.md)
- [系统字典设计](dictionary.md)
- [OAuth2 / OIDC 授权服务设计](oauth2-authorization.md)
