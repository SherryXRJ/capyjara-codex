# 后端持久化分层约定

> 状态：已确认。本文定义业务代码中 Service、Repository、Mapper 的职责边界和分页类型流转。

## 1. 调用关系

业务持久化按单表或跨表用例选择调用路径：

```text
单表：Controller → Service → Mapper → Mapper XML → Database
跨表：Controller → Service → Repository → 多个 Mapper → Mapper XML → Database
```

依赖由上层指向下层。Controller 处理 HTTP 请求与响应；Service 执行业务规则和用例编排；Mapper 按表提供数据库操作；用例需要组合多个 Mapper 时，再由 Repository 封装跨表数据访问流程。自定义 SQL 放在 Mapper XML。

## 2. 各层职责

### Mapper

- 按单表划分，基于 MyBatis-Plus `BaseMapper<Entity>` 提供该表的基础访问。
- Mapper 本身可承担单表 Repository 的职责；简单单表用例可由 Service 使用一个 Mapper。
- 自定义查询、更新和软删除等方法只在接口声明签名，SQL 放在 `src/main/resources/mapper/` 下按业务目录组织的 XML 中。
- 不负责跨表访问组合和事务编排。

### Repository

- 只在一个业务用例需要组合多个单表 Mapper 时增加，按业务聚合组织并组合相关 Mapper，避免一个 Service 直接依赖多个 Mapper。
- 暴露具有业务含义的数据访问方法，例如分页查询、读取有效记录、统计关联数据、写入或软删除。项目禁止 `SELECT ... FOR UPDATE` 查询，使用普通读取和条件更新，保留事务及唯一约束。
- 将 MyBatis-Plus Wrapper、Mapper 调用和持久化细节留在 Repository/Mapper 层；Service 不构造 Wrapper。
- 业务 Service/Repository 不直接使用 `JdbcTemplate`、`DataSource` 或 JDBC API；业务数据库访问经 MyBatis Mapper 和 XML 完成。框架要求的 JDBC Repository 属于框架集成，不适用此业务代码约束。
- 不承载业务决策，例如是否允许删除内置记录、业务编码格式校验和对外错误语义，这些规则留在 Service。
- 聚合 Repository 不继承 MyBatis-Plus `IService` 或 `IRepository`；Repository 自己定义业务所需的数据访问方法。

### Service

- 单表简单用例可依赖一个 Mapper；需要组合多个 Mapper 的用例通过 Repository 访问数据，Service 不直接组合多个 Mapper。
- 负责业务校验、事务边界、业务异常、当前用户审计信息以及缓存失效等用例规则。
- 可以协调多个 Repository 完成跨业务聚合的用例；不要求一个 Service 只能有一个数据访问依赖。

Repository 可直接使用具体类实现；只有存在多种实现或需要独立抽象边界时才拆分接口与实现类，不强制为每个 Repository 增加一对接口和实现。

## 3. 分页类型流转

分页查询仍由 MyBatis-Plus 执行。单表 Mapper 或跨表 Repository 返回 MyBatis-Plus `Page<Entity>`；Service 将其记录转换为业务响应 DTO，再创建 common-web 的 `PageResult<DTO>`。HTTP API 不暴露 MyBatis-Plus 类型。

```java
// Repository：组合查询条件并调用单表 Mapper
public Page<SysDictTypeEntity> findTypes(long page, int size, String code, String name) {
    return dictTypeMapper.selectPage(
            new Page<>(page, size),
            buildTypeQuery(code, name));
}

// Service：映射响应 DTO 和公共分页响应
public PageResult<DictionaryTypeResponse> listTypes(DictionaryTypeQuery query) {
    Page<SysDictTypeEntity> result = dictionaryRepository.findTypes(
            query.getPage(), query.getSize(), query.getDictCode(), query.getDictName());

    return PageResult.of(
            result.getCurrent(),
            Math.toIntExact(result.getSize()),
            result.getTotal(),
            result.getRecords().stream().map(DictionaryTypeResponse::from).toList());
}
```

Service 接触 MyBatis-Plus 的 `Page` 类型是已接受的内部实现取舍；Controller 和 API DTO 仍只依赖公共 `PageQuery`、`PageResult`。不引入 MyBatis-Plus `IService`/`IRepository` 作为业务 Service 或跨表聚合 Repository 的基类。

## 4. 实施约定

- 新增业务持久化时按 Mapper 单表、Repository 跨表聚合、Service 业务用例的职责划分。
- 重构现有 Service 时，若它直接依赖多个 Mapper，则将这些 Mapper 的组合迁入 Repository；Wrapper 和查询细节留在 Mapper/Repository，事务、业务判断、缓存行为保留在 Service。
- Mapper XML 的命名空间使用 Mapper 接口全限定名，并由服务配置统一加载。
- 修改边界时同步更新对应领域设计与 Authorization Server Skill，并通过 Maven 构建验证。
