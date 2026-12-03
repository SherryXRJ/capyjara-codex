# 架构文档

架构事实、决策和待确定事项集中记录在本目录。总览先描述系统边界和跨组件流程；专题文档展开单个组件。文档中的状态区分已确认、候选和待讨论，避免把方案假设当成最终决定。

## 文档

- [公共核心契约](common-core.md)：无框架公共枚举、稳定字典编码及依赖边界。

- [公共安全设计](common-security.md)：LoginUser、当前用户获取和身份适配边界。

- [整体架构总览](overview.md)：系统目标、服务边界、部署入口和第一阶段浏览器登录闭环。
- [后端公共 Web 契约设计](common-web.md)：跨后端模块复用的 JSON 响应结构、错误码契约和职责边界。
- [后端持久化分层约定](backend-persistence.md)：Service、聚合 Repository、单表 Mapper、Mapper XML 及分页类型流转。
- [后端公共缓存设计](cache.md)：JetCache + Redis 统一业务缓存、精简 common-cache 职责及接入约定。
- [用户与账号模型](users.md)：Web 管理用户与移动端 C 端用户的边界及账号生命周期讨论，不涵盖认证授权流程。
- [系统字典设计](dictionary.md)：字典类型、字典值的数据模型及其约束。
- [认证与授权流程设计](authentication.md)：本地登录接入 Spring Security、验证码和锁定流程，以及 JSON 与 OAuth2/OIDC 协议端点的响应边界。
- [OAuth2 / OIDC 授权服务设计](oauth2-authorization.md)：授权码流程、客户端、Scope/Consent、Token 内容及 AS 授权状态持久化。
- [BFF 与 Gateway 设计](bff.md)：浏览器 OAuth2 Client 流程、Spring 官方实现参考，以及 BFF Session/Authorized Client 的 Redis 存储方向。
- [角色与权限设计](role-permission.md)：角色、菜单、API 权限及全局权限操作目录的设计讨论。
- [Authorization Server 综合专题（迁移索引）](authorization-server.md)：原综合稿已拆分迁移，本文仅保留新专题索引。

## 决策状态

- **已确认**：用户明确采纳，可作为后续设计和实现依据。
- **候选**：当前建议或选择方向，仍需讨论确认。
- **待讨论**：尚未形成决定，不应在实现中自行假定。
- **已替代**：被更新决定取代，仅作为历史背景保留。
