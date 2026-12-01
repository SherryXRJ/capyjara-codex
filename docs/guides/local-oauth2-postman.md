# 本地 OAuth2 / OIDC Postman 验证

本文用于本地 Authorization Server（默认 `http://localhost:9000`）的人工验证。流程使用本地账号登录、Authorization Code + PKCE、OIDC UserInfo；只适用于本地开发。

## 初始化数据

初始化脚本已在当前 MySQL 中创建/确认 `sys_web_user` 表，并准备 `admin` 测试用户；密码使用 BCrypt 保存。OAuth2 客户端保存在 Spring Security 官方表 `oauth2_registered_client`，不是独立的 `oauth_client` 表。

Postman 专用客户端配置如下：

| 配置 | 值 |
|---|---|
| Client ID | `capy-jara-postman` |
| Client authentication | `none`（Public client） |
| Redirect URI | `https://oauth.pstmn.io/v1/callback` |
| Grant types | Authorization Code、Refresh Token |
| Scopes | `openid profile email` |
| PKCE | 必须，使用 `S256` |
| Access Token 有效期 | 10 分钟 |
| Refresh Token 有效期 | 14 天 |

这个公开客户端只供 Postman 本地流程验证；PKCE 必须启用。不要将其作为服务端 BFF 客户端使用。初始化账号的临时密码不要用于其他环境，验证完请更换或删除该账号。

## Postman 准备

建立 Postman Environment，设置下列变量：

```text
baseUrl       = http://localhost:9000
clientId      = capy-jara-postman
redirectUri   = https://oauth.pstmn.io/v1/callback
scope         = openid profile email
state         = 手工生成的随机字符串
codeVerifier  = 下方命令生成
codeChallenge = 下方命令生成
```

在终端生成 PKCE 参数，把结果填进 Environment。Verifier 使用 32 个随机字节的十六进制形式，固定为 64 个字符，不会包含 Base64 折行：

```bash
CODE_VERIFIER="$(openssl rand -hex 32)"
CODE_CHALLENGE="$(printf '%s' "$CODE_VERIFIER" | openssl dgst -binary -sha256 | openssl base64 -A | tr '+/' '-_' | tr -d '=')"
printf 'codeVerifier=%s\ncodeChallenge=%s\n' "$CODE_VERIFIER" "$CODE_CHALLENGE"
printf 'verifyCodeChallenge='
printf '%s' "$CODE_VERIFIER" | openssl dgst -binary -sha256 | openssl base64 -A | tr '+/' '-_' | tr -d '='
printf '\n'
```

最后输出的 `verifyCodeChallenge` 必须与 `codeChallenge` 完全一致。授权请求使用这一组的 `codeChallenge`，兑换授权码时使用同一次生成的 `codeVerifier`；不要把不同次运行的值混用。

在 Postman Settings 中关闭自动跟随重定向，或在单个授权请求中关闭 Follow redirects，以便读取授权码回调的 `Location` 响应头。保持同一个 Postman Cookie Jar，所有请求都使用 `localhost` 这个相同主机名。

项目自有 API 的成功响应使用整数 `code=200`。登录的预期失败使用 HTTP 200，验证码无效为 50001、账号密码错误为 50002、锁定为 50003、停用为 50004；请求参数无效为 10001。请同时检查响应体 code，具体规则见 [认证专题](../architecture/authentication.md)。OAuth2/OIDC 端点按协议判断 HTTP 状态和响应字段。

## 请求顺序

下面的 cURL 可逐条导入 Postman（Import → Raw text）。Postman 对相同主机自动保存和发送 `SESSION`、`XSRF-TOKEN` Cookie。

### 1. 检查服务

```bash
curl --include '{{baseUrl}}/actuator/health'
```

预期 `status` 为 `UP`。数据库和 Redis 连通性也应为 `UP`。

### 2. 获取 CSRF Token

```bash
curl --include '{{baseUrl}}/api/auth/csrf'
```

确认 Postman Cookie Jar 收到了 `XSRF-TOKEN` Cookie。把该 Cookie 的原始值放入 Environment 变量 `xsrfCookieToken`，登录请求的 `X-XSRF-TOKEN` 请求头使用它。JSON 中的 `data.token` 是经过 BREACH 保护编码的值，不要直接作为此请求头的值。

### 3. 获取验证码

```bash
curl --include '{{baseUrl}}/api/auth/captcha'
```

响应中的 `data.captchaId` 填入 `captchaId`；`data.imageData` 是 PNG data URI，可复制到浏览器地址栏查看图片。读出算术答案后填入 `captchaCode`。验证码只能成功使用一次，登录失败后请重新获取。

### 4. 登录

```bash
curl --include --request POST '{{baseUrl}}/api/auth/login' \
  --header 'Content-Type: application/json' \
  --header 'X-XSRF-TOKEN: {{xsrfCookieToken}}' \
  --data '{
    "account": "admin",
    "password": "<本地初始化密码>",
    "captchaId": "{{captchaId}}",
    "captchaCode": "{{captchaCode}}"
  }'
```

预期 HTTP 200、响应 `code` 为 `OK`，并且 Cookie Jar 保存 `SESSION`。如果出现 CSRF 错误，重新请求 CSRF Token 和验证码，再确认同一个 Cookie Jar 与 `localhost` 主机名。

### 5. 发起授权请求并取回授权码

```bash
curl --include --get '{{baseUrl}}/oauth2/authorize' \
  --data-urlencode 'response_type=code' \
  --data-urlencode 'client_id={{clientId}}' \
  --data-urlencode 'redirect_uri={{redirectUri}}' \
  --data-urlencode 'scope={{scope}}' \
  --data-urlencode 'state={{state}}' \
  --data-urlencode 'code_challenge={{codeChallenge}}' \
  --data-urlencode 'code_challenge_method=S256'
```

预期 HTTP 302，`Location` 指向 `https://oauth.pstmn.io/v1/callback`，查询参数包含 `code` 和原样返回的 `state`。确认 `state` 一致后，将 `code` 填入 `authorizationCode`。授权码短时有效且只能兑换一次。

### 6. 使用授权码兑换 Token

```bash
curl --include --request POST '{{baseUrl}}/oauth2/token' \
  --header 'Content-Type: application/x-www-form-urlencoded' \
  --data-urlencode 'grant_type=authorization_code' \
  --data-urlencode 'client_id={{clientId}}' \
  --data-urlencode 'redirect_uri={{redirectUri}}' \
  --data-urlencode 'code={{authorizationCode}}' \
  --data-urlencode 'code_verifier={{codeVerifier}}'
```

预期响应包含 `access_token`、`refresh_token`、`id_token` 和 `token_type`。把 `access_token`、`refresh_token` 分别保存为 `accessToken`、`refreshToken`。若兑换失败，请重新执行授权请求生成新授权码；检查 verifier 与生成 challenge 时使用的是同一个 Environment。

### 7. 验证 OIDC UserInfo

```bash
curl --include '{{baseUrl}}/userinfo' \
  --header 'Authorization: Bearer {{accessToken}}'
```

预期响应返回当前用户的 OIDC 标准资料 Claim。Discovery 文档可用以下请求检查：

```bash
curl --include '{{baseUrl}}/.well-known/openid-configuration'
```

### 8. 可选：刷新 Token

```bash
curl --include --request POST '{{baseUrl}}/oauth2/token' \
  --header 'Content-Type: application/x-www-form-urlencoded' \
  --data-urlencode 'grant_type=refresh_token' \
  --data-urlencode 'client_id={{clientId}}' \
  --data-urlencode 'refresh_token={{refreshToken}}'
```

## 常见失败点

- `invalid_client`：确认 `client_id` 完全一致；该 Postman 客户端是 Public client，不发送 `client_secret`。
- `invalid_grant`：授权码已过期/使用过、`redirect_uri` 不完全匹配，或 PKCE verifier 不对应。
- 被重定向到 Vue 登录页：授权请求未带上刚登录的 `SESSION` Cookie。检查 Postman Cookie Jar、主机名是否统一为 `localhost`，并重新登录。
- CSRF 错误：`X-XSRF-TOKEN` 请求头应与 Cookie Jar 中原始 `XSRF-TOKEN` Cookie 值相同；不要使用 `/api/auth/csrf` JSON 中经过编码的 `data.token`。保持同一个 Cookie Jar，并重新获取 CSRF Cookie 和验证码后再试。
- `invalid_scope`：请求只使用客户端已登记的 `openid profile email`。

认证码、Access Token、Refresh Token 和 Session Cookie 均属于敏感凭证，不要粘贴到公开日志或提交到仓库。
