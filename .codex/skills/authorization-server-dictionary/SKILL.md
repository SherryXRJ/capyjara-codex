---
name: authorization-server-dictionary
description: 在本项目实现或维护字典 CRUD、批量选项查询及 JetCache Redis 字典缓存，或迁移现有 Spring Cache 实现时使用。
---

# 字典管理与缓存实施指南

## 开始前

沿用 [模块入口](../authorization-server/SKILL.md) 的公共约定，读取 [字典架构](../../../docs/architecture/dictionary.md) 和 [公共响应契约](../../../docs/architecture/common-web.md)。数据库和 Redis 联调按 [本地调试 Skill](../local-dev-debug/SKILL.md) 执行。

当前字典已使用 JetCache + Redis，公共集成在 common-cache。先读取 [公共缓存设计](../../../docs/architecture/cache.md)，维护时核对字典架构第 9、10 节与实际代码。

## 管理与查询

- 基于 controller/service/repository/mapper/entity 的 dictionary 子包维护业务。DictionaryManagementService 通过聚合字典类型和值 Mapper 的 DictionaryRepository 访问数据库；分页 Repository 返回 MyBatis-Plus `Page`，Service 转换为公共分页响应。SQL 初始化脚本位于本模块 resources/db/schema/。职责细节见 [后端持久化分层约定](../../../docs/architecture/backend-persistence.md)。
- 内置类型和值检查 built_in_flag，执行不可修改、删除保护。自定义数据保持审计、软删除、有效记录唯一及引用完整性。
- 删除类型前检查有效子值。修改或删除自定义字典值时不检查业务数据引用；删除值前端需弹窗提醒业务数据中的旧编码不会自动变更。
- 业务表查询统一经 MyBatis Mapper/XML；禁止在字典 Service/Repository 使用 `JdbcTemplate`、`DataSource` 或 JDBC API。
- 前端批量选项接口按字典专题处理参数、去重、缺失类型与空选项，返回轻量 DTO 并设置 no-store。管理分页、详情和业务写入合法性校验查 MySQL。
- 字典写入审计直接使用 SecurityUtils.requireWebLoginUser().userId()；当前仅做登录与用户群体保护，角色权限功能落地后再补 @PreAuthorize。
- 路径参数显式声明 @PathVariable("dictTypeId") / @PathVariable("dictValueId")，当前 Maven 未启用 -parameters，省略名称会导致 HTTP 参数绑定失败。修改相关路由时通过 HTTP 层测试验证，不能仅调用 Service 验收。
- Postman 联调文件及使用说明见 [字典架构的联调入口](../../../docs/architecture/dictionary.md#11-postman-联调入口)。接口路径、字段或认证方式变化时同步维护导入文件。

## JetCache 改造流程

缓存策略及一致性边界以 [字典架构缓存章节](../../../docs/architecture/dictionary.md#9-字典缓存策略) 为准。

1. 沿用父 POM 锁定的 JetCache 版本和 common-cache 集成，升级时重新核对 Boot BOM、Java 25、Spring Data Redis 和 Jackson 3 兼容性。验证连接复用、方法代理、TTL 与 JSON/DTO 往返；DTO 按公共设计实现 CacheJsonValue，扩展值结构时补充编解码测试。
2. DictionaryCacheService 单类型公开查询改用 @Cached，key 使用 args[0]。按架构使用 REMOTE 和明确的缓存名称，TTL 采用全局默认加注解覆盖。批量查询和启动预热通过独立 Bean 调用，核对名称、area、键转换与删除操作一致。
3. 有效类型无值时缓存空数组；不存在或软删除的类型返回领域错误，数据库查询异常向上传递，避免异常被当成空值缓存。
4. 复用 common-cache 的 afterCommit 失效能力，传入缓存标识及类型编码。修改类型编码清除旧、新键；维护字典值清除所属类型键。公共模块负责 JetCache 删除结果检查和重试。确保事务回滚不触发失效；方法返回不等于事务提交。
5. Redis 读取或回填故障时返回 MySQL 查询结果。失效失败记录安全日志并触发有界重试，数据库已提交的结果按真实提交状态响应。按实际重试生命周期检查应用重启等情况下的缺口，TTL 提供后续恢复机会。
6. 应用启动预热有效类型，缓存丢失后仍可由正常查询回填。多实例共用 Redis，缓存为最终一致性。迁移使用新命名空间，协调混合版本发布与回滚，检查 Session、授权状态等既有 Redis 使用者的回归结果。

首期批量调用按类型访问缓存及数据库。后续若批量负载需要 MGET 和批量回填，再单独优化。

## 验收场景

- CRUD 校验、重复编码、内置保护、缺失数据、软删除与唯一标识复用、删除值提示及审计字段。
- 批量选项的认证保护、参数约束、去重、分组、排序、缺失类型、有效空列表和 no-store。
- 冷缓存查询回填、热缓存避免数据库访问、Jackson JSON 往返、TTL、启动预热与缓存丢失后的恢复。
- 各写入成功后的失效、事务回滚保留缓存、类型改名清理两键，多个实例读取共享数据。
- Redis 故障回源、回填失败仍返回查询结果、失效失败重试和 TTL 恢复；数据库故障返回系统错误。
- 真实集成测试使用独立类型和缓存键，结束后清理本次测试数据；分别报告模拟测试与真实 MySQL/Redis 覆盖情况。

## 官方资料

- [JetCache 方法缓存](https://github.com/alibaba/jetcache/blob/master/docs/CN/MethodCache.md)
- [JetCache 兼容说明](https://github.com/alibaba/jetcache/blob/master/docs/CN/Compatibility.md)
