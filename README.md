# Capyjara Codex

基于 Java 25 的管理后台脚手架工程。目前先梳理整体架构，尚未开始服务和前端实现。

## 当前共识

- 第一阶段目标是完成“管理端 + 认证服务 + 一个最小受保护 API”的浏览器登录授权闭环。
- Gateway/BFF、Authorization Server、Resource Server 作为三个独立服务；Nginx 是唯一公网入口。
- 前后端分离；前端采用 Vue 3 + TypeScript；浏览器采用 BFF，Token 保存在服务端。
- 整体设计和状态见 [架构文档索引](docs/architecture/README.md) 与 [整体架构总览](docs/architecture/overview.md)。
- 全仓库工程约束见 [AGENTS.md](AGENTS.md)。

## 工程基线

- JDK 25
- Maven 3.8.6，沿用指定安装中的 `settings.xml`
- Spring Boot 4 / Spring Cloud 2025 版本线；Spring 依赖由 BOM 管理，具体补丁版本开工前核对兼容矩阵
- MySQL、Redis、Nginx、MyBatis-Plus；具体版本和配置待专题设计

## 当前状态

仓库保留 Maven 多模块骨架和架构讨论文档。此前试写的认证服务代码、本地数据库迁移和容器编排配置已清理；服务实现会在整体架构和验收范围进一步确定后分小任务进行。
