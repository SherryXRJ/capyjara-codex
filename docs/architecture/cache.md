# 后端公共缓存设计

> 状态：common-cache 与字典的 JetCache + Redis 接入已实现。本文是跨后端服务缓存约定和 common-cache 职责的唯一事实来源。字典业务规则见 [字典专题](dictionary.md)。

## 1. 目标与适用范围

后端可从数据库等事实来源重新加载的业务查询缓存统一采用 JetCache + Redis。首个接入场景为 Authorization Server 字典选项，后续用户资料、菜单等业务缓存沿用本契约。各业务在接入时确认缓存内容、有效期、失效范围与故障策略。

Session、OAuth2Authorization、Token、授权码、验证码、登录失败计数和限流等状态按所属架构专题及生命周期维护。其过期、消费、撤销及认证保护语义由对应组件实现。

## 2. common-cache 模块

common-cache 位于 capyjara-backend/ 下，与 common-web、authorization-server 平级，是父 POM 聚合的公共模块。业务服务依赖 common-cache；common-cache 只依赖缓存集成所需的基础组件。JetCache 版本在父工程集中管理，Spring 组件优先沿用 Boot BOM。

| common-cache 承担 | 业务服务承担 |
|---|---|
| JetCache 依赖集成、公共配置与显式启用入口 | 服务的 Redis 外部连接参数、缓存扫描包 |
| Jackson 3 值编解码集成与类型恢复约定 | 具体 DTO、所需 DTO 类型的受控声明 |
| Key 前缀规则、全局默认 TTL、公共统计配置 | 缓存名称、业务 Key、特殊 TTL |
| 事务提交后失效、结果检查与有界重试 | 数据变更影响哪些缓存 Key |
| 公共错误日志及可复用观测接入 | 故障回源或拒绝访问策略、业务预热 |

业务方法直接使用 JetCache 的 @Cached 等注解及 API。common-cache 维持薄集成层，首期提供上述实际需要的配置与事务失效能力。无需引入 CacheDefinition 注册表、自定义缓存注解或另一套通用读写 API。

common-web 维护 HTTP 响应与错误码，common-cache 维护缓存集成。公共缓存模块不依赖业务服务、Controller、Entity、Mapper 或 HTTP 响应结构，业务数据加载由消费者实现。

## 3. 缓存声明与 TTL

首期采用 CacheType.REMOTE。全局默认 TTL 为 10 分钟，可外部配置；业务需要不同有效期时使用 @Cached 的 expire/timeUnit 覆盖。注解固定 TTL 随代码发布，频繁环境调整的默认策略通过配置维护。

同一 area/name 标识共享一套一致的缓存策略。不同方法确需独立缓存、独立 TTL 时定义不同名称。若通过 JetCache API 为单条数据写入指定 TTL，需同时确认后续注解回填的默认 TTL；最终以已验证的写入优先级为准。

缓存名和业务 Key 显式声明。Redis 命名空间包含项目、服务、业务及格式版本，避免服务间意外共享和升级格式冲突。缓存扫描包由各应用明确指定，方法通过 Spring 代理调用；当前编译条件下可使用 args[0] 等位置参数表达式。

## 4. 序列化、连接与启用

统一使用 Jackson 3 值编解码，核对 JetCache 所选版本的编码器注册、缓存包装、集合和 DTO 类型恢复行为。Key 转换与 Value 编解码分别配置。反序列化限制使用明确业务 DTO 范围，由各服务提供必要类型信息。

优先验证 JetCache Spring Data Redis 集成复用现有 RedisConnectionFactory，复用外部连接信息。接入时检查实际连接池及自动装配，验证 Spring Session、RedisTemplate 与协议存储继续使用预期组件。

各服务通过 @Import(CommonCacheConfiguration.class) 显式启用，并使用 @EnableMethodCache 指定扫描包。首期使用 default area，Key 为 name + 字符串业务键，areaInCacheName=false。

2026-12-03 锁定 JetCache 2.7.9，使用 jetcache-anno 与 jetcache-redis-springdata，不引入 JetCache Boot starter 或额外 Redis 客户端。Spring Data Redis 复用应用的 RedisConnectionFactory，Spring 版本继续由 Boot 4.0.10 BOM 管理。Java 25 下已通过构建与真实 Redis 验证。JetCache 为 Apache-2.0 许可；本次兼容验证不等于完整依赖漏洞扫描。

2.7.9 的 Jackson 3 Key 转换支持不能替代 Value 编解码。CacheJsonCodec 使用独立 Jackson 3 mapper，将包装值、expireTime、accessTime 写入带类型信息的 JSON。业务 DTO 实现 CacheJsonValue 以允许受控恢复，当前支持该 DTO、标量及顶层列表（统一为 ArrayList）；未允许的类型拒绝反序列化。扩展嵌套集合或 Map 前补充类型与往返验证。该格式用于内部缓存，不是 API 返回格式。

配置 capyjara.cache.default-ttl 默认 PT10M，capyjara.cache.statistics-interval-minutes 默认 0（关闭统计）。外部变量分别为 CAPYJARA_CACHE_DEFAULT_TTL 和 CAPYJARA_CACHE_STATISTICS_INTERVAL_MINUTES。字典保留旧 AUTHORIZATION_SERVER_DICTIONARY_CACHE_TTL 作为默认 TTL 的回退输入，新变量优先；该兼容输入现在作用于本应用全局缓存默认值。注解 expire/timeUnit 可覆盖全局默认值。

## 5. 事务与一致性

缓存使用最终一致性。写入先更新事实来源，事务提交成功后删除相关缓存，后续读取回填。事务回滚时保留缓存。common-cache 的失效能力接收缓存标识和业务 Key，各服务负责确定失效集合。

失效组件调用同一 JetCache 缓存实例，保持 area、name、键转换一致，并检查 CacheResult 返回码及异常。首期每个 Key 最多执行 3 次进程内有界尝试，日志记录失败；任务不持久化，耗尽或进程中断后由 TTL 兜底。数据库已提交时，响应反映实际提交结果。

方法成功返回不能代替事务提交确认，单纯叠加事务和失效注解需要验证其执行时机。并发旧值回填窗口属于当前最终一致性边界。

## 6. 故障与观测

故障处理由缓存用途决定。字典等可重建的展示缓存读取或回填失败时使用数据库结果；其他业务缓存接入时明确策略。数据源异常向业务层传播，避免将故障缓存成有效空结果。空集合、null 和不存在记录的缓存规则由业务确定。

检查 JetCache 的默认错误处理是否满足业务策略，回填、删除及异步结果均需验证。日志记录缓存标识、操作和错误类别，避免输出缓存值、凭据或其他敏感数据。按需要启用缓存访问统计以定位命中率和故障。

## 7. 实施顺序与验收

1. 在项目 Java 25 / Boot 4 基线上固定 JetCache 版本，核对依赖、许可证、安全公告和传递依赖。先验证方法代理、连接、TTL、Jackson 3 和 DTO 回读。
2. 创建精简 common-cache，接入公共配置及事务失效能力；消费者按需声明依赖和启用范围。
3. 首先迁移字典缓存，采用独立格式版本前缀，按字典专题协调旧、新实例及回滚。
4. 执行缓存故障、事务提交/回滚、失效重试、多实例及真实 Redis 验证；回归认证、Session、OAuth2 等现有行为。

依赖基线见第 4 节，字典迁移清单见 [字典专题第 10 节](dictionary.md#10-jetcache-改造清单)。其他业务在接入时补充本域缓存策略，逐步复用已验证能力。

## 8. 官方资料

- [JetCache 发布记录](https://github.com/alibaba/jetcache/releases)
- [兼容说明](https://github.com/alibaba/jetcache/blob/master/docs/CN/Compatibility.md)
- [方法缓存与注解](https://github.com/alibaba/jetcache/blob/master/docs/CN/MethodCache.md)
- [配置与序列化](https://github.com/alibaba/jetcache/blob/master/docs/CN/Config.md)
