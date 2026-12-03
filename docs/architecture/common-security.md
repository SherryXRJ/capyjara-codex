# 公共安全与当前用户

## 模块与身份模型

common-security 是后端 Maven 公共模块，依赖方向为服务依赖公共模块。它提供身份视图、当前线程身份读取、MVC 参数解析，不加载用户或角色数据库、不配置认证链、不隐式启用 Session、JWT 或方法授权。

不可变 LoginUser 字段为 userId（自增 INT）、userType（WEB/CLIENT，保留未来群体扩展）、account、displayName、email、roleCodes、permissions。用户以 (userType,userId) 联合标识，避免两个用户表的 ID 冲突；资料可空，集合不可变且不为 null。模型不携带密码、凭据、Token 或 Authentication。

服务通过 @Import(CommonSecurityConfiguration.class) 启用。认证 principal 实现 LoginUserPrincipal，提供 toLoginUser()，也可直接使用 LoginUser principal。普通代码注入 CurrentLoginUserProvider，find() 在未认证/匿名时返回空，require() 抛认证异常；已认证但未接入模型的主体抛配置错误，不静默视为匿名。Controller 使用 @CurrentLoginUser LoginUser user，沿用同一 Provider。仅支持当前线程 SecurityContext，异步线程传递需显式设计。

## Authorization Server 首期接入

WebUserPrincipal 保留既有 Session JSON 结构及 OAuth2/OIDC 身份契约，通过适配方法生成 LoginUser。尚无角色权限数据时 roleCodes、permissions 均为空，不授予隐含管理员权限。Spring Security 的密码因子 authority 不作为业务权限暴露。

GET /api/auth/me 要求登录，返回 HTTP 200 / code=200 / data=LoginUser。未登录继续使用现有 401 响应。字典写入审计通过 SecurityUtils.requireWebLoginUser() 取用户 ID，统一执行 WEB 群体检查。字典管理接口维持已登录保护，待角色授权功能完成后增加 @PreAuthorize。

## 授权规则与时效

业务权限码沿用角色专题的小写资源前缀加操作规则，字典拟定为 sys:dictionary:read/create/update/delete。管理类型和值的列表/详情对应 read，新增对应 create，修改对应 update，删除对应 delete。前端表单选项查询暂维持任意已登录用户可用，独立于管理权限。角色矩阵和初始化授权随角色功能落地，当前不修改数据库授权关系。

角色功能接入时，LoginUser.permissions 与 Authentication 的业务 authorities 必须来自同一授权结果。角色编码单独表示，不自动推导 ROLE_ 权限或绕过操作检查。身份域检查及资源归属由服务负责，按钮显隐不能代替接口授权。

Session 当前保存登录身份快照；引入角色权限后需要同步定义授权变更时刷新或撤销已有 Session 的机制，不能只刷新 Redis 后假设 Session 权限已更新。当前没有业务权限快照，公共模块不自动刷新。

## Resource Server 后续接入

Resource Server 尚未建立，本次只提供复用契约。按 OAuth2 架构，JWT 只承载可信用户标识，不携带细粒度角色权限；先完成签名、issuer、audience、有效期校验，再按 user_type/user_id 从 Redis 查询当前授权数据，构造对应 principal 与 Authentication。JWT scope 与业务权限分开处理，Redis 授权数据失效策略沿用角色专题。未来 JWT 适配只在 Resource Server 注册，不因公共依赖自动获得 Session 能力；Authorization Server 如需接受 Bearer Token，另配置认证链和适配器。

## 全局获取入口

普通 Java 代码可直接调用 SecurityUtils.requireLoginUser()，允许匿名的逻辑使用 SecurityUtils.findLoginUser() 返回 Optional。CurrentLoginUserProvider 委托同一解析入口，Controller 注解继续委托 Provider。工具类不缓存用户或保存另一份 ThreadLocal；未认证、匿名、主体不支持等处理一致。字典直接使用 SecurityUtils.requireWebLoginUser().userId()，公共方法使用 common-core 的 UserTypeEnum.WEB 编码校验 WEB 用户群体，不匹配时返回访问拒绝。

| 调用入口 | 适用场景 |
|---|---|
| `@CurrentLoginUser LoginUser user` | Controller 参数自动解析，要求登录 |
| `CurrentLoginUserProvider.require()` / `find()` | 需要通过依赖注入获取当前用户的组件 |
| `SecurityUtils.requireLoginUser()` | 要求登录，不限制用户群体 |
| `SecurityUtils.findLoginUser()` | 允许未登录，返回 Optional |
| `SecurityUtils.requireWebLoginUser()` | 要求登录且属于 WEB 群体，否则分别触发未认证或访问拒绝 |

Web 用户入口只校验身份群体，不代表拥有管理员角色或字典操作权限。角色权限落地后仍需独立的方法授权和数据归属校验；不提供要求调用方传入字符串群体的公开重载。

UserTypeEnum 等跨模块稳定字典枚举定义于 [common-core](common-core.md)，本模块只承载身份解析机制。
