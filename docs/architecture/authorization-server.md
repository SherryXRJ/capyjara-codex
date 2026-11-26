# Authorization Server 综合专题（已迁移）

本文原先汇总 Authorization Server、OAuth2/OIDC、登录、用户、角色权限、Token 和 Redis 设计。内容已拆分至以下专题，不再作为架构事实来源：

- [整体架构总览](overview.md)：服务边界、工程划分和第一阶段闭环。
- [认证与授权流程设计](authentication.md)：本地登录、验证码、失败锁定和认证响应边界。
- [OAuth2 / OIDC 授权服务设计](oauth2-authorization.md)：客户端、Scope、Consent、Token 和授权状态持久化。
- [BFF 与 Gateway 设计](bff.md)：浏览器 OAuth2 Client、BFF Session、Authorized Client 和 Token Relay。
- [用户与账号模型](users.md)：用户群体、账号字段和生命周期。
- [角色与权限设计](role-permission.md)：业务角色、菜单/API 权限及 Redis 权限缓存。

后续以对应专题中的最新决定为准。本文保留为迁移索引，确认无需兼容旧链接后可删除。
