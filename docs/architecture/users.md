# 用户与账号模型

> 状态：设计中。本文只讨论用户群体、账号资料和用户生命周期，不讨论 Security 认证/授权流程、Token 用户标识或角色权限设计。

## 1. 范围与关联专题

本文逐步承接用户账号相关决策。认证凭据和登录行为见[认证与授权流程设计](authentication.md)；用户身份在 OAuth2/OIDC Token 中的表达见[OAuth2 / OIDC 授权服务设计](oauth2-authorization.md)。角色和权限由[角色与权限设计](role-permission.md)讨论。

## 2. 已确认边界

- 用户分为 **Web 管理后台用户** 和 **移动端 C 端用户** 两个相互隔离的群体，不跨端复用账号。
- 首期只实现 Web 管理后台用户；移动端 C 端用户后续接入。
- Web 管理用户与移动端 C 端用户的数据保存在同一个 MySQL 数据库中，按不同数据表隔离。
- Web 管理用户表和移动端 C 端用户表均使用自增 `id` 作为各自表内的主键。
- Web 管理用户由管理员通过管理页面创建，并维护其账号资料。
- Web 管理页面提供账号创建、启用/停用、软删除和由管理员发起的密码重置功能；首期不提供用户自助找回/重置密码。重置操作接收新密码并在服务端生成密码哈希，响应不返回密码或哈希。账号字段重复校验的具体代码实现放到后续 Skill 讨论。
- 首个 Web 管理员通过数据库初始化手动写入。
- 移动端 C 端用户在初期由管理后台人员录入创建；自助注册或其他来源后续再讨论。
- 软删除数据初期只通过数据库手动恢复，不提供页面恢复功能。
- Web 管理用户的登录账号、邮箱和手机号分别在 Web 用户群体内唯一；邮箱和手机号为未来扩展保留，可选填写。登录账号仅允许英文字母和数字，且大小写不敏感。
- Web 管理用户字段长度：`account` 最长 16 位，`display_name` 最长 32 位，邮箱最长 64 位，手机号最长 16 位；账号写入数据库前统一转换为小写。
- 启用/停用状态列命名为 `user_status`，引用通用 `STATUS` 字典，业务表保存稳定字典值，不保存中文标签。状态与全局软删除标记分开建模。
- 不增加 `delete_by`；删除审计使用公共字段 `delete_at`、`delete_flag`。

## 3. Web 管理用户表 DDL 草案

```sql
CREATE TABLE `sys_web_user` (
    `id`            INT          NOT NULL AUTO_INCREMENT COMMENT '主键',
    `account`       VARCHAR(16)  NOT NULL COMMENT '登录账号，写入前统一转为小写',
    `display_name`  VARCHAR(32)  NOT NULL COMMENT '显示名称',
    `email`         VARCHAR(64)  NULL COMMENT '邮箱，可选',
    `mobile`        VARCHAR(16)  NULL COMMENT '手机号，可选',
    `user_status`   VARCHAR(32)  NOT NULL DEFAULT 'ENABLED' COMMENT '用户状态，引用 STATUS 字典值',
    `password_hash` VARCHAR(255) NOT NULL COMMENT '密码哈希，算法与编码格式由登录认证专题确定',

    `create_by`     INT          NOT NULL COMMENT '创建人',
    `create_at`     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `update_by`     INT          NOT NULL COMMENT '更新人',
    `update_at`     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
                                    ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    `delete_at`     DATETIME(3)  NULL COMMENT '删除时间，未删除时为空',
    `delete_flag`   VARCHAR(2)   NULL DEFAULT 'NO' COMMENT '删除标记：NO=未删除，NULL=已删除',

    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_web_user_account_delete` (`account`, `delete_flag`),
    UNIQUE KEY `uk_sys_web_user_email_delete` (`email`, `delete_flag`),
    UNIQUE KEY `uk_sys_web_user_mobile_delete` (`mobile`, `delete_flag`)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COMMENT='Web 管理用户';
```

账号、邮箱和手机号分别唯一；可选邮箱和手机号未填写时保存为 `NULL`。软删除时 `delete_flag` 置为 `NULL`，恢复时重新置为 `NO` 并清空 `delete_at`，由唯一索引检查是否与有效记录冲突。

本表不创建到字典表或其他业务表的数据库外键。`user_status` 值与 `STATUS` 字典项之间的关联由业务代码校验和维护。`password_hash` 仅确定字段用途和预留长度；密码哈希算法、编码格式及认证处理留给后续登录认证专题。

## 4. 待讨论事项

1. **邮箱和手机号规范化**：邮箱大小写/空格和手机号格式规则待确认。各字段分别唯一的业务规则已确定，重复校验实现细节留给后续 Skill。
2. **状态字典维护**：通用 `STATUS` 字典及其 `ENABLED`、`DISABLED` 字典值定义见 [系统字典设计](dictionary.md)。

用户表遵守根目录 `AGENTS.md` 中关于自增 `INT` 主键和公共字段的约束。账号停用对登录 Session、Token 的影响属于认证专题；账号字段重复校验的代码实现步骤留给后续 Skill。


## 5. Web 用户角色分配

接口：`GET /api/admin/users/{userId}/roles` 返回当前未删除的角色 ID 数组；`PUT /api/admin/users/{userId}/roles` 提交完整的 `{"roleIds":[1,2]}`，空数组撤销全部。当前仅实现 Web 管理用户，目标用户从 sys_web_user 校验未删除，不支持用该接口给 CLIENT 群体分配角色；停用用户仍允许由管理端维护角色。

写入采用事务内差异更新：保留未变关联，软删除取消的关联，为新增角色插入关联；取消后重新分配生成新关联，不恢复软删除历史行。同用户群体角色校验与有效记录唯一索引共同维护关系合法性。禁止重复、null、非正数或超过100项的 roleIds；角色必须未删除且属于 WEB。新增分配只允许启用角色；已绑定的停用角色可以保留或撤销，不因编辑强制删除，运行时解析接入后仍需过滤停用角色。

Service 执行业务规则，UserRoleRepository 聚合单表 Mapper，SQL 位于 Mapper XML；用户审计字段普通 UPDATE 协调同用户的整组保存，不使用 SELECT FOR UPDATE 或乐观版本校验。管理接口要求已登录 WEB 身份，写请求沿用 CSRF，正式方法权限随运行时授权闭环接入。业务日志只记录操作者、目标用户 ID 和变更数量，不记录账号密码或请求完整内容。

已有角色列表接口 `/api/admin/roles?userType=WEB&roleStatus=ENABLED` 可供选择新角色；回显需结合已绑定停用角色展示。用户角色保存目前仅写入 MySQL，不建立 Redis 用户角色缓存，不改变已有 Session 或 JWT 的权限；这些属于后续权限闭环。

错误码30001–30004由 UserRoleApiErrorCodeEnum 定义：用户不存在、角色无效或跨群体、重复选择、新增分配停用角色。返回规则沿用公共 Web 契约。无需新增表，使用 sys-role-schema.sql 已定义的 sys_user_role。
