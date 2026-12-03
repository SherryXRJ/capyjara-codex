# 后端公共核心契约

common-core 是无框架、无第三方依赖的 Maven 公共模块，承载多个后端模块使用的稳定类型。当前仅包含 UserType 与 EnableStatus，不承载业务 Service、数据库访问、缓存、认证流程或 HTTP 契约，不预建通用工具集合。

| 字典编码 | Java 枚举 | 稳定值 |
|---|---|---|
| USER_TYPE | com.capyjara.common.core.enums.UserType | WEB、CLIENT |
| STATUS | com.capyjara.common.core.enums.EnableStatus | ENABLED、DISABLED |

code() 返回数据库与 JSON 使用的稳定编码；不保存中文标签，展示标签和排序仍由数据库字典维护。UserType 保留已有 subjectPrefix()，确保 OAuth2/OIDC 的 web:id、client:id 主体格式不变。

Authorization Server 与 common-security 显式依赖 common-core。UserType 替代 AuthorizationServerUserPrincipal 内部原有枚举；Web 用户状态使用 EnableStatus，公共 Web 身份检查使用 UserType。LoginUser.userType 暂保持 String 编码，避免扩张本次模型迁移范围。

仅抽取存在实际跨模块用途、程序逻辑依赖其稳定取值的枚举。自定义字典和业务专属类型留在所属业务；不因为字典内置就全部搬入公共模块。内置编码增加或变更时同步维护初始化 SQL、迁移数据、枚举和使用方，并验证与现有 Session、Token 数据的兼容性。

common-web 继续负责响应、错误码与分页；common-security 负责认证身份获取；common-cache 负责缓存机制。依赖方向只能由消费者指向 common-core，common-core 不反向依赖这些模块。

公共模块统一位于 capyjara-backend/common/，由 common/pom.xml 聚合并作为父 POM，继承顶级版本与工具链管理。业务服务按需依赖具体公共模块的既有 Maven 坐标，不依赖聚合父模块来引入全部组件。
