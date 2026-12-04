---
name: authorization-server-role
description: 在本项目开发或维护角色 CRUD、启停、删除与菜单操作授权关系管理时使用；运行时权限与 Session/JWT 接入范围须依据角色权限架构确认。
---

# 角色管理与授权关系维护

沿用 [Authorization Server 入口](../authorization-server/SKILL.md)。开始前读取 [角色权限设计](../../../docs/architecture/role-permission.md) 的角色、授权关系和管理 API 章节，以及 [持久化分层](../../../docs/architecture/backend-persistence.md)。

## 实施边界

- RoleManagementService 负责业务规则和事务，RoleRepository 聚合各单表 Mapper；SQL 放在 resources/mapper/role。分页返回 MyBatis-Plus Page，由 Service 转为公共 PageResult。
- 角色编码允许修改并再次校验同用户群体有效记录唯一性；用户群体创建后固定。停用保留关联；删除软删除用户角色、角色菜单及角色操作关联。
- Web 用户角色查询及分配按 [用户设计第 5 节](../../../docs/architecture/users.md) 维护。完整 roleIds 按差异写入，空数组清空；校验未删除用户、角色有效性和 WEB 群体。新分配拒绝停用角色，已绑定的停用角色允许保留或撤销。Redis 用户角色缓存和请求鉴权另行接入。
- 菜单操作配置调整时，未变的菜单操作关联保留 ID 和角色授权；取消的操作由 MenuRepository 同事务软删除菜单操作关联和引用它的角色操作授权，不删除角色菜单可见关联。新增或取消后再加回的操作需要重新授权，不能恢复历史权限。
- 授权请求只提交页面及 menuActionIds，后端校验群体、启用状态、操作归属及祖先完整性，自动包含有效祖先目录。整组保存，空集合清空；不加版本字段或乐观锁，以后保存结果为准。
- 禁用查询悲观锁。授权和删除先执行角色审计字段 UPDATE，协调同角色写入；不要把它描述为查询锁或全局并发一致性保证。
- schema 使用 sys-role-schema.sql，不自动创建角色业务数据。MenuSchemaMapper 过渡已结束，菜单删除依赖必需的 sys_role_menu 表。
- 业务日志直接记录写操作已执行，不绑定事务。运行时权限、缓存、Session 更新和方法授权的完成情况按架构文档单独核对，不因管理表可写而视为已接入。

## 验收

- 覆盖分页、唯一冲突、编码修改、群体不可变、启停与删除、授权回显、祖先补齐、重复/失效/跨菜单操作拒绝及空集合撤销。
- 验证菜单操作配置重复保存 ID 稳定、仅取消项撤权、新增项不自动授权、取消后加回使用新 ID 且不恢复历史授权，以及整组清空。
- 核对 HTTP 路径参数和嵌套集合校验；业务异常沿用整数错误码，安全处理沿用现有认证链。
- 已初始化的联调库可用 `-Dtest=RoleExternalStorageTest,MenuExternalStorageTest -Dsurefire.failIfNoSpecifiedTests=false -DrunExternalRoleValidation=true -DrunExternalMenuValidation=true` 验证角色与菜单联动，测试事务自动回滚。
- 外部连接使用 [本地调试 Skill](../local-dev-debug/SKILL.md)，报告模拟测试、真实存储覆盖及清理情况。
