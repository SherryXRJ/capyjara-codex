---
name: backend-common-web
description: 在定义或修改 capyjara-backend/common/common-web 中跨后端模块复用的 HTTP API 响应与错误码契约时使用；不用于单个业务模块的接口或异常实现。
metadata:
  short-description: 后端公共 Web 契约模块指南
---

# 后端公共 Web 模块指南

本 Skill 约束 `capyjara-backend/common/common-web` 的职责和演进方式。模块继承 `common/pom.xml`，业务服务按需依赖其既有 Maven 坐标。具体公共契约以 [`docs/architecture/common-web.md`](../../../docs/architecture/common-web.md) 为准；更新字段、通用错误码或状态映射前，先在该文档讨论确认。

## 模块定位

`common-web` 是后端 Maven 子模块，为多个后端服务提供稳定、最小化的 HTTP API 公共契约。依赖方向为业务服务依赖 `common-web`；`common-web` 不依赖 Authorization Server、Gateway/BFF、Resource Server 或任何业务模块。

## 职责范围

模块只承载确认需要跨模块复用的 Web API 基础能力：

- 统一 API 成功与失败响应的公共结构。
- 统一跨服务分页请求参数和分页结果结构；筛选字段、排序白名单和业务记录 DTO 留在消费者模块。
- 由架构文档确认的少量跨服务通用错误码；当前包括未认证、无权限、无效请求和服务端内部错误。
- 若 MVC 与 Spring Security Filter 等不同处理层都需要写出同一响应格式，可提供不绑定业务域的 JSON 响应写入能力，避免各服务重复序列化逻辑。
- 必要的、与上述公共契约直接相关的公共异常类型；只承载稳定的错误码和安全的展示消息，不承载业务状态或业务数据。

具体 DTO 名称、字段、错误码命名、HTTP 状态映射以及语言由架构文档确定。公共错误码应保持稳定；需要兼容性变更时先识别所有子模块调用方并安排迁移。

## 明确不负责

- Authorization Server 的验证码、凭证、账号锁定或 Token 领域错误码与异常映射。
- Gateway/BFF、Resource Server 或其他服务的领域错误、业务规则和错误响应策略。
- OAuth2/OIDC 协议端点的响应、异常转换、重定向或协议错误码。协议端点必须保持协议语义，不包进项目自有 API 响应。
- Controller、业务 Service、领域 DTO/Entity、Repository、数据库表或 Redis 状态。
- 用户、客户端、角色、权限、菜单等业务模型，或 Token Claim、认证主体和授权判断。
- 无明确跨模块消费者的字符串、集合、日期、加密、文件或其他通用工具集合。
- 默认依赖 Spring Security、MyBatis、Redis、数据库驱动或某个具体后端服务。公共 JSON 写入若需要框架能力，只引入完成职责所需的最小依赖。

业务模块保留自己的错误类型和映射逻辑；它们可以将本地错误映射为公共响应结构，但不得把模块专属错误码塞进公共错误目录。

## 整数业务码方案实施

当前契约见 [公共 Web 契约](../../../docs/architecture/common-web.md)，整数业务码已实现。后续扩展沿用以下约定。

- 将 `ApiResponse.code` 和 `ApiErrorCode.code()` 改为 `int`，错误码接口保留 `message()` 并移除 `httpStatus()`。成功使用 200，系统异常使用 500，公共错误码和号段分配以架构专题为准。
- 公共码由 common-web 定义。消费者模块定义领域错误枚举，按登记号段分配稳定编号，默认消息使用中文，前端按完整业务码判断。
- 业务成功、请求解析/校验失败和预期业务拒绝统一 HTTP 200。Security 未认证、无权限及 CSRF 拒绝保留 401/403，意外服务故障保留 500 或适用的 5xx，协议端点遵循框架和协议。
- 迁移时检查 Controller 的 201/204、MVC Advice、Security Handler、登录 Filter、测试断言及调用说明，避免遗漏字符串 code 和旧 HTTP 状态。各处理器落实所属场景的 HTTP 语义。
- 验证 JSON code 序列化为数字、中文消息和失败 data=null，以及公共错误、领域错误和 Security/协议响应边界。

## 增加或修改公共能力

1. 先确认该能力确实属于跨模块 Web 契约，而非单个服务的业务行为；说明将由哪些模块消费。
2. 若涉及响应结构、错误码或 HTTP 状态语义，先在唯一的架构专题中完成讨论和记录，不通过 Skill 或代码悄悄冻结决策。
3. 优先选择最小、稳定的公共 API；避免为单一调用方提前抽象扩展点，也不复制业务模块的异常处理器。
4. 分页请求使用 `PageQuery` 的 `page`、`size` 字段；默认页码为 1、默认每页 20 条、最大每页 100 条。消费者接口使用 `@Valid` 校验参数并将错误映射到公共 `INVALID_REQUEST`。排序与筛选保持业务专属。分页模型不直接暴露 MyBatis-Plus 类型；单表 Mapper 或跨表 Repository 使用 MyBatis-Plus `Page<T>` 执行查询并返回结果，业务 Service 将记录映射为 DTO，再构造公共 `PageResult<T>`。为 MyBatis-Plus 配置 `PaginationInnerInterceptor`、正确数据库类型和最大页大小；排序列仅使用服务端白名单。Repository 分层细节见 [后端持久化分层约定](../../../docs/architecture/backend-persistence.md)。
5. 依赖只朝向稳定的公共基础库；禁止反向依赖具体服务。`common-web` 不依赖 MyBatis-Plus、数据库或 Web 框架。版本由父 POM / Spring Boot BOM 管理，不在模块内随意覆盖。
6. 变更公共 API 前检查所有后端子模块的生产代码、测试和序列化行为；执行覆盖公共模块与消费者的 Maven reactor 构建及适用验证。
7. 汇报受影响模块、兼容性结果和未覆盖场景。除非用户明确要求，不执行 Git 提交、推送或发布。

## 关联事实来源

- `docs/architecture/overview.md`：Maven 模块布局及公共模块职责边界。
- `docs/architecture/authentication.md`：登录、验证码和 Security 异常响应边界；认证专属错误仍归 Authorization Server。
- `AGENTS.md`：Java/Maven 基线、依赖管理、前后端边界和工程约束。
