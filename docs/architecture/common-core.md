# 后端公共核心契约

common-core 是无框架、无第三方依赖的 Maven 公共模块，承载多个后端模块使用的稳定类型。当前包含 UserTypeEnum、EnableStatusEnum、YesNoFlagEnum、DeleteFlagEnum 与 PermissionActionEnum，不承载业务 Service、数据库访问、缓存、认证流程或 HTTP 契约，不预建通用工具集合。

| 字典编码 | Java 枚举 | 稳定值 |
|---|---|---|
| USER_TYPE | com.capyjara.common.core.enums.UserTypeEnum | WEB、CLIENT |
| STATUS | com.capyjara.common.core.enums.EnableStatusEnum | ENABLED、DISABLED |
| 权限操作编码 | com.capyjara.common.core.enums.PermissionActionEnum | query、create、delete、update、import、export |

YesNoFlagEnum 提供稳定的 YES/NO 标记编码，字典类型和值的 built_in_flag 使用该枚举创建自定义记录、判断内置保护。它是字段标记契约，不新增数据库字典类型。delete_flag 使用 NO/NULL 的软删除约定，不适用该枚举。

DeleteFlagEnum 单独表达业务表软删除：NOT_DELETED.code() 为字符串 NO，DELETED.code() 为 Java null（入库必须为 SQL NULL，不是字符串 NULL）。字典创建记录使用 NOT_DELETED，替代 Service 内的 ACTIVE_FLAG 常量。

MyBatis-Plus 实体只在 `deleteFlag` 上标记一个 `@TableLogic(value = "NO", delval = "null")`。框架不支持同一实体的多个逻辑删除字段，因此 `deleteAt` 保持普通映射字段，删除时由自定义 SQL 同步设为当前时间；不能给 `deleteAt` 再加 `@TableLogic`，也不能依赖逻辑删除注解自动维护删除时间。恢复记录时将 `delete_flag` 设回 `NO` 并清空 `delete_at`，由数据库唯一约束检查冲突。

code() 返回数据库与 JSON 使用的稳定编码；不保存中文标签，展示标签和排序仍由数据库字典维护。UserTypeEnum 保留已有 subjectPrefix()，确保 OAuth2/OIDC 的 web:id、client:id 主体格式不变。

Authorization Server 与 common-security 显式依赖 common-core。UserTypeEnum 替代 AuthorizationServerUserPrincipal 内部原有枚举；Web 用户状态使用 EnableStatusEnum，公共 Web 身份检查使用 UserTypeEnum。LoginUser.userType 暂保持 String 编码，避免扩张本次模型迁移范围。

仅抽取存在实际跨模块用途、程序逻辑依赖其稳定取值的枚举。自定义字典和业务专属类型留在所属业务；不因为字典内置就全部搬入公共模块。PermissionActionEnum 与权限目录 schema 的内置操作编码、名称和排序保持一致。内置编码增加或变更时同步维护初始化 SQL、迁移数据、枚举和使用方，并验证与现有 Session、Token 数据的兼容性。

common-web 继续负责响应、错误码与分页；common-security 负责认证身份获取；common-cache 负责缓存机制。依赖方向只能由消费者指向 common-core，common-core 不反向依赖这些模块。

公共模块统一位于 capyjara-backend/common/，由 common/pom.xml 聚合并作为父 POM，继承顶级版本与工具链管理。业务服务按需依赖具体公共模块的既有 Maven 坐标，不依赖聚合父模块来引入全部组件。
