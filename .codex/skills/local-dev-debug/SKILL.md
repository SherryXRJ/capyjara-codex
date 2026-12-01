---
name: local-dev-debug
description: 在本项目本地开发调试需要连接 MySQL、Redis 等远程服务时使用；涵盖 SSH 本地端口转发、外部连接配置和安全连通性检查。
metadata:
  short-description: 本地调试与远程依赖连接
---

# 本地调试与远程依赖连接

本 Skill 说明如何在本地开发时通过 SSH 隧道访问项目依赖。它不定义生产部署方式，也不替代各模块的架构与实现 Skill。

## 配置约定

- 本地敏感配置放在仓库根目录 `.env` 或其他 Git 忽略的外部文件中。仓库 `.gitignore` 已忽略 `.env` 和 `.env.*`，但提交前仍需检查 Git 状态。
- `.env` 仅是配置存放方式，Spring Boot 不会自动加载普通 `.env` 文件。通过 IDE、终端或启动脚本将配置导入应用进程环境；不要假定 `source .env` 可处理所有 dotenv 语法。
- Spring Boot 数据源使用 JDBC URL，例如 `SPRING_DATASOURCE_URL=jdbc:mysql://127.0.0.1:13306/<database>?useUnicode=true&characterEncoding=UTF-8&preserveInstants=true&connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true`，并单独配置 `SPRING_DATASOURCE_USERNAME`、`SPRING_DATASOURCE_PASSWORD`。Spring Authorization Server 官方 MySQL Schema 要求通过 Connector/J 这些时区参数准确保存时间戳。
- Redis 使用 `SPRING_DATA_REDIS_HOST=127.0.0.1`、`SPRING_DATA_REDIS_PORT=16379`，按服务要求配置用户名和密码。
- SSH 隧道配置只保存服务器地址、SSH 用户、SSH 端口、本地/远程转发端口和私钥路径等必要参数。私钥内容、数据库密码不得写进仓库或聊天；私钥文件应由本机安全保存，并优先使用 SSH agent 或权限受限的密钥文件。
- `scripts/start-dev-tunnels.sh` 使用 `SSH_HOST` 作为 SSH 入口；`MYSQL_REMOTE_HOST`、`REDIS_REMOTE_HOST` 分别指定从 SSH 入口主机可访问的 MySQL/Redis 目标主机，端口由 `MYSQL_REMOTE_PORT`、`REDIS_REMOTE_PORT` 指定。目标主机可用主机 B 的内网 IP 或从主机 A 可解析的内网 DNS 名称；两项未配置时均回退为 `127.0.0.1`，兼容服务与 SSH 入口在同一主机的场景。
- 若 MySQL/Redis 只绑定主机 B 的 `127.0.0.1`，主机 A 无法通过主机 B 的内网地址访问时，单跳转发不够，需要配置经主机 A 到主机 B 的第二跳 SSH 隧道。若使用主机 B 内网地址，应只开放主机 A 到对应服务端口的内网访问，不把数据库或 Redis 暴露到公网。
- 本地应用始终连接本地转发地址和端口。确认本地端口映射与 JDBC URL、Redis 配置一致。

## 调试流程

1. 读取配置时避免打印 `.env` 内容、密码、令牌、私钥或完整连接串。检查前先确认 `.env` 存在，缺少必要参数时仅报告变量名。
2. 本项目 MySQL/Redis 双隧道通过 `scripts/start-dev-tunnels.sh` 启动。脚本从根目录 `.env` 读取 SSH 入口、服务目标主机和端口、密钥路径及本地转发端口，使用 `ExitOnForwardFailure` 建立本地转发，前台运行并在 `Ctrl-C` 时关闭。若脚本失败，根据提示检查所需变量、SSH 凭据、主机 A 到服务目标主机的网络可达性和端口占用；不要回显 `.env` 内容。
3. 按层次验证连接：先确认本地转发端口可连接，再验证服务协议握手，最后验证认证与简单只读请求。MySQL TCP 握手只证明服务可达，不证明数据库凭据、库名或权限正确；需有 JDBC 驱动和可用客户端后才可验证完整登录。Redis 在认证成功后可用 `PING` 检查。
4. 若出现 `Connection refused`，先检查 SSH 隧道是否运行、端口映射是否匹配，以及远端服务是否在 SSH 主机可访问的地址和端口监听。若 TCP 可达但认证失败，再检查账号、密码、Redis ACL 用户和数据库权限。
5. 若执行环境禁止网络套接字或监听本地端口，说明这是运行权限问题；需要时对具体连接命令申请授权。不要改用不安全的方式绕开边界，也不要把探测失败误报为凭据错误。
6. 完成调试后说明验证层级和结果；若启动了隧道，告知它是否仍在运行，并在用户要求或调试结束时关闭对应进程。不要擅自更改远端数据库或 Redis 数据。

## 状态与安全边界

- 本地开发权限不等于生产数据库操作授权。默认仅做连接验证和只读检查；DDL、迁移、写入、清理或重启远程服务前，先确认任务授权和影响范围。
- SSH 警告或连接失败应如实报告，不从警告推断服务已受损。
- 本 Skill 不保存任何实际 IP、端口、用户名、密码、数据库名或私钥路径；这些值属于本机环境配置。
