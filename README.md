# mall-swarm 售后 Agent

本项目基于 [macrozheng/mall-swarm](https://github.com/macrozheng/mall-swarm) 改造，保留商品、订单、会员、营销、权限、搜索、监控等商城微服务，并新增独立的 `mall-agent` 售后服务。售后服务负责生成和确认退款提案，通过 Feign 调用 `mall-portal` 获取可信订单支付信息，不跨服务直读订单库，也不允许客户端直接指定支付宝交易号发起退款。

仓库同时包含官方管理端和移动商城前端。开发环境可通过一份 Docker Compose 文件启动完整服务、中间件和网页，也可以在相同环境中运行 Maven 全量测试。

## 功能概览

- 完整商城微服务：Gateway、Auth、Admin、Portal、Search、Demo、Monitor。
- 管理端和移动商城：`mall-admin-web`、`mall-app-web`。
- 售后提案：绑定订单、退款金额、原因、版本和操作者身份。
- 二次确认：使用 `proposalId + expectedVersion` 防止确认过期提案。
- 可信支付映射：`orderId -> Alipay tradeNo` 只由 `mall-portal` 返回。
- 可靠消息：MySQL Outbox、RabbitMQ Publisher Confirm、Inbox 去重和 DLQ。
- 退款账本：Agent 与 Portal 双账本记录副作用，超时进入 `UNKNOWN` 后查询对账。
- 服务端鉴权：Gateway 认证、订单归属校验、BOLA 防护和内部服务令牌。
- 可执行验收：真实中间件读写、完整服务健康检查、安全检查和售后链路 smoke。

## 系统架构

```mermaid
flowchart LR
    AdminWeb[mall-admin-web] --> Gateway[mall-gateway]
    AppWeb[mall-app-web] --> Gateway
    Gateway --> Auth[mall-auth]
    Gateway --> Admin[mall-admin]
    Gateway --> Portal[mall-portal]
    Gateway --> Search[mall-search]
    Gateway --> Agent[mall-agent]

    Agent -->|Feign: 订单与支付引用| Portal
    Agent --> AgentDB[(MySQL Agent tables)]
    Agent -->|Outbox| RabbitMQ[(RabbitMQ)]
    RabbitMQ -->|Inbox| Portal
    Portal -->|退款与查询| Alipay[Alipay SDK]

    Admin --> MySQL[(MySQL)]
    Portal --> MySQL
    Portal --> Redis[(Redis)]
    Portal --> Mongo[(MongoDB)]
    Search --> ES[(Elasticsearch IK)]
    Admin --> MinIO[(MinIO)]
    Gateway --> Nacos[(Nacos)]
    Auth --> Nacos
    Monitor[mall-monitor] --> Nacos
```

售后退款的核心链路如下：

1. 客户端提交订单号、退款金额和原因，`mall-agent` 创建 `DRAFT` 提案。
2. 服务端通过 Feign 向 `mall-portal` 查询订单归属和可信支付引用。
3. 操作者使用当前版本确认提案，提案与 Outbox 事件在同一事务写入 MySQL。
4. Publisher 将事件发送至 RabbitMQ；Portal Inbox 对重复消息幂等去重。
5. Portal 根据服务端保存的订单支付映射执行退款，并写入退款账本。
6. 外部结果不确定时标记 `UNKNOWN`，后续通过退款查询接口对账，不盲目重试。

## 技术栈

| 分类 | 组件 |
| --- | --- |
| 后端 | Java 17、Spring Boot 3.5、Spring Cloud 2025、Spring Cloud Alibaba、OpenFeign |
| 网关与认证 | Spring Cloud Gateway、Sa-Token、JWT |
| 数据 | MySQL 8、Redis 7、MongoDB 4.4 |
| 消息与搜索 | RabbitMQ 3.8、Elasticsearch 8 + IK |
| 注册与监控 | Nacos 2.1、Spring Boot Admin |
| 对象存储 | MinIO |
| 前端 | Vue、Vite、Element Plus、uni-app |
| 支付 | 支付宝 Java SDK，开发环境仅验证协议或沙箱 |
| 构建与部署 | Maven、Docker、Docker Compose、Nginx |

## 目录结构

```text
mall-swarm/
├─ mall-admin/          后台管理服务
├─ mall-auth/           认证服务
├─ mall-common/         公共模块和跨服务 DTO
├─ mall-demo/           示例服务
├─ mall-gateway/        API 网关
├─ mall-monitor/        服务监控
├─ mall-portal/         移动商城、订单支付和退款执行
├─ mall-search/         商品搜索
├─ mall-agent/          售后提案、审批、消息和对账
├─ frontends/           管理端与移动商城前端
├─ deploy/              Dockerfile、Compose 和初始化脚本
├─ document/sql/        数据库脚本
├─ scripts/mall-swarm/  真实服务 smoke
└─ tests/mall_swarm/    Compose、前端来源和脚本合同测试
```

## 环境要求

- Docker Desktop，建议为 Docker 分配至少 8 GB 内存。
- Python 3.12，用于运行 smoke 和合同测试。
- 仅在不使用 Docker 测试服务时需要本机 Java 17、Maven 3.9 和 Node.js。

Windows 用户需确保 Docker Desktop 已切换到 Linux containers。首次构建会下载 Maven、npm 和各中间件镜像，耗时取决于网络情况。

## 快速启动

在仓库根目录执行：

```bash
docker compose -f deploy/compose.integration.yml --profile apps build
docker compose -f deploy/compose.integration.yml --profile apps up -d --wait
```

启动完成后可以访问：

| 服务 | 地址 |
| --- | --- |
| 管理端 | http://127.0.0.1:18090 |
| 移动商城 | http://127.0.0.1:18091 |
| Gateway | http://127.0.0.1:18201 |
| Admin API | http://127.0.0.1:18080 |
| Portal API | http://127.0.0.1:18085 |
| Agent API | http://127.0.0.1:18088 |
| Nacos | http://127.0.0.1:8850/nacos |
| RabbitMQ 管理页 | http://127.0.0.1:15673 |
| MinIO Console | http://127.0.0.1:19101 |
| Elasticsearch | http://127.0.0.1:19200 |

停止服务：

```bash
docker compose -f deploy/compose.integration.yml --profile apps down
```

默认本地密码只用于开发环境。部署到共享环境前必须通过环境变量替换，不能沿用 Compose 中的本地默认值。

## 配置项

常用环境变量如下；完整配置以 `deploy/compose.integration.yml` 和各模块 `application-*.yml` 为准。

| 环境变量 | 用途 | 本地默认值 |
| --- | --- | --- |
| `MALL_DEV_MYSQL_PASSWORD` | MySQL 应用账号密码 | `mall_local_only` |
| `MALL_DEV_RABBIT_PASSWORD` | RabbitMQ 应用账号密码 | `mall_local_only` |
| `MALL_DEV_MINIO_ACCESS_KEY` | MinIO Access Key | `mall_minio_local` |
| `MALL_DEV_MINIO_SECRET_KEY` | MinIO Secret Key | `mall_minio_local_only` |
| `MALL_DEV_INTERNAL_SERVICE_TOKEN` | Agent 与 Portal 内部调用凭证 | 本地占位值 |
| `MALL_DEV_MEMBER_JWT_SECRET` | 商城用户 JWT 密钥 | 本地占位值 |
| `MALL_DEV_ADMIN_JWT_SECRET` | 管理端 JWT 密钥 | 本地占位值 |
| `MALL_MINIO_PUBLIC_URL` | 浏览器可访问的对象地址 | `http://127.0.0.1:19100` |
| `MALL_ALIPAY_APP_ID` | 支付宝应用 ID | 无 |
| `MALL_ALIPAY_PRIVATE_KEY` | 应用私钥 | 无 |
| `MALL_ALIPAY_PUBLIC_KEY` | 支付宝公钥 | 无 |
| `MALL_ALIPAY_GATEWAY_URL` | 支付宝网关 | 由环境配置 |

不要把真实支付密钥写入仓库。推荐通过未提交的本地环境文件、系统环境变量或部署平台的 Secret 管理器注入。

## 售后 API

### 创建退款提案

```bash
curl -X POST http://127.0.0.1:18088/api/after-sale/proposals \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer <access-token>" \
  -d '{
    "orderId": 1001,
    "requestedRefundAmount": 10.00,
    "reason": "商品破损"
  }'
```

返回值包含服务端生成的 `proposalId`、当前 `version`、状态、订单快照和政策引用。客户端不能提交或覆盖支付宝交易号。

### 确认退款提案

```bash
curl -X POST http://127.0.0.1:18088/api/after-sale/proposals/<proposal-id>/confirm \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer <access-token>" \
  -d '{"expectedVersion": 1}'
```

版本不一致、订单不属于当前用户、金额超出可退金额或提案已确认时，服务端会拒绝请求。内部订单支付和退款接口位于 `mall-portal`，仅允许携带内部服务令牌的服务调用，不应直接暴露给浏览器。

## 测试

### Python 合同测试

```bash
python -m pytest -q
```

### 前端检查

```bash
cd frontends/mall-admin-web
npm ci
npm run type-check
npm run build-only
```

```bash
cd frontends/mall-app-web
npm ci
npm run tsc
npm run build:h5
```

两个前端共用的安全、数量组件和运行时默认值回归测试位于仓库根目录：

```bash
node --test --test-isolation=none tests/frontend/*.test.mjs
```

### 真实中间件 Java 全量测试

本项目不把无中间件的 Spring 上下文测试作为正式验收。下面的命令会在 Compose 网络中连接真实 MySQL、Redis、MongoDB、RabbitMQ、Nacos、Elasticsearch 和 MinIO，再运行 Maven Reactor：

```bash
docker compose -f deploy/compose.integration.yml --profile tests run --rm mall-tests
```

测试失败时命令返回非零退出码，不会切换到内存实现或把依赖缺失标记为通过。

## 真实服务验证

完整环境启动后执行：

```bash
python scripts/mall-swarm/live_smoke.py --component full-stack
python scripts/mall-swarm/live_smoke.py --component middleware
python scripts/mall-swarm/live_smoke.py --component gateway
python scripts/mall-swarm/live_smoke.py --component security
python scripts/mall-swarm/live_smoke.py --component agent-e2e
```

也可以一次运行全部检查：

```bash
python scripts/mall-swarm/live_smoke.py --component all
```

退出码约定：

- `0`：真实连接和断言通过。
- `1`：服务已连接，但业务断言失败。
- `2`：缺少服务、配置或外部授权，状态为 blocked。

`agent-e2e` 会创建临时售后数据，验证提案确认、Outbox 发布、RabbitMQ 消费和双退款账本收敛，最后清理本次 smoke 创建的记录。支付宝真实商户退款需要商户资质和授权；未配置时必须保持 blocked，不能用本地协议结果替代。

## 常见问题

### 端口已被占用

检查上表中的端口是否被其他容器或本机服务使用。修改 Compose 端口映射后，也要同步设置对应的 `*_BASE_URL`，否则 smoke 仍会访问默认地址。

### 服务已启动但没有注册到 Nacos

先确认 `nacos` 健康，再检查服务是否使用 Compose 内部地址 `nacos:8848`。不要在容器内使用 `127.0.0.1:8848` 访问 Nacos。

### 前端首次构建很慢

首次 `npm ci` 和 Vite 构建需要下载完整依赖。网络中断后可以重新执行原构建命令；不要复用一个未完成的 `node_modules` 目录冒充冷构建结果。

### 退款处于 UNKNOWN

`UNKNOWN` 表示外部请求可能已经到达支付渠道，但本地没有得到确定结果。此时应执行退款查询和账本对账，不能直接重复退款。

### npm audit 存在上游告警

两个官方前端仍包含上游依赖链告警。升级前应分别验证管理端和 uni-app 构建，不建议直接执行 `npm audit fix --force`，以免跨主版本破坏运行时。

## 安全与部署说明

- 生产环境必须替换所有本地默认密码、JWT 密钥和内部服务令牌。
- Gateway 之外的内部接口应限制在容器网络或内网，并配置网络访问控制。
- 支付回调必须验签，退款必须以服务端订单支付映射为准。
- Outbox、Inbox 和退款账本不能共用可被客户端覆盖的幂等键。
- MySQL、MinIO、RabbitMQ 和 Elasticsearch 数据卷需要定期备份并验证恢复。
- 上线前还需要完成容量基线、故障注入、回滚演练、TLS、监控告警和一段时间的稳定性观察。

## 上游与许可证

商城基础代码来自 `macrozheng/mall-swarm`，具体版本和改动范围见 [UPSTREAM.md](UPSTREAM.md)。项目沿用 Apache License 2.0，详见 [LICENSE](LICENSE)。
## Production verification and IDEA

The verification commands below must be run from the checkout being tested. Capture the exact baseline with
`$sha = (git rev-parse HEAD).Trim()`; the central governance evidence is accepted only when every record uses that
40-character SHA.

~~~powershell
python .\scripts\mall-swarm\production_readiness.py --describe
docker compose -f deploy/compose.integration.yml --profile apps up -d --wait
Invoke-WebRequest http://127.0.0.1:18080/actuator/health
Invoke-WebRequest http://127.0.0.1:18085/actuator/health
Invoke-WebRequest http://127.0.0.1:18088/actuator/health
~~~

Import the root pom.xml into IntelliJ IDEA to run an individual Java service or Maven Reactor tests. MySQL, Redis, MongoDB, Nacos, RabbitMQ, Elasticsearch, MinIO and Gateway remain Compose dependencies; IDEA only runs the Java process.

~~~powershell
python .\scripts\mall-swarm\live_smoke.py --component full-stack
python .\scripts\mall-swarm\live_smoke.py --component middleware
python .\scripts\mall-swarm\live_smoke.py --component gateway
python .\scripts\mall-swarm\live_smoke.py --component security
python .\scripts\mall-swarm\live_smoke.py --component agent-e2e
python .\scripts\mall-swarm\http_probe.py --env-var MALL_GATEWAY_BASE_URL --path /actuator/health --samples 100
python .\scripts\mall-swarm\fault_injection_smoke.py
python .\scripts\mall-swarm\recovery_smoke.py
~~~

Authorized Alipay sandbox or merchant refund verification must be run by the user and attached as current-commit evidence. Protocol-only or local adapter results do not satisfy this gate.
The fault-injection helper stops RabbitMQ, waits for the restarted node to become healthy, and reruns the middleware
write/read checks. The recovery helper restarts the full stack, retries Compose convergence once to cover the observed
Nacos registration race, and then requires all eight Spring services to be healthy and registered. Authorized Alipay
sandbox verification, an approved previous-image rollback, authenticated business flows, and public stability
observation still require user-provided access or release artifacts and remain blocked when absent.

~~~powershell
$sha = (git rev-parse HEAD).Trim()
$centralRoot = "D:\Code\agent study" # change to your central governance checkout
python (Join-Path $centralRoot "governance\project_status.py") mall-swarm (Join-Path $centralRoot "reports\mall-swarm\production-v4\evidence.json") --expected-commit $sha
~~~

Exit code 0 means all gates passed, 1 means an assertion failed after connection, and 2 means a service, configuration or external authorization is missing and remains blocked. Do not run npm audit fix --force.

## Quantitative baseline and evidence

The current acceptance branch has a reproducible record in the central governance repository: `reports/mall-swarm/production-v4/quantitative-summary.json`. The Gateway `/actuator/health` probe is retained only as a local smoke baseline and is explicitly `resume_eligible: false`; it must not be presented as business QPS, capacity, or performance improvement. The local record includes 21 Python tests, 6 frontend Node tests, the real-middleware Maven Compose suite, RabbitMQ fault injection, Nacos recovery and cold-start convergence. A 500-request read-only business-path baseline against `/mall-portal/home/content` reached 192.28 QPS at concurrency 8 (P95 63.93 ms) and 210.85 QPS at concurrency 32 (P95 217.33 ms), with 100% success; raw outputs are in `reports/mall-swarm/production-v4/raw/business-load/`. This is a current baseline, not a before/after improvement claim or public capacity guarantee. Authenticated admin/order flows, after-sale Agent E2E, Alipay merchant authorization and public stability remain `blocked`.

### Browser evidence

The following screenshots were captured from the Compose stack on the verification branch. They demonstrate that the
admin login shell and the public mobile web navigation render without browser page errors; they are visual evidence,
not a substitute for authenticated gateway/security, refund, Alipay, rollback, or public-stability gates.

| Surface | Screenshot |
| --- | --- |
| Admin login shell | ![Mall admin login](docs/images/production-v4/mall-admin-login.png) |
| Mall app user page, desktop viewport | ![Mall app user page desktop](docs/images/production-v4/mall-app-user-desktop.png) |
| Mall app user page, iPhone 14 viewport | ![Mall app user page mobile](docs/images/production-v4/mall-app-user-mobile.png) |

## Windows PowerShell canonical commands

Run these from the repository root. Import `pom.xml` into IntelliJ IDEA to run an individual Java service; Compose still owns middleware and service discovery.

```powershell
docker compose -f deploy/compose.integration.yml --profile apps up -d --wait
Invoke-WebRequest http://127.0.0.1:18201/actuator/health
Invoke-WebRequest http://127.0.0.1:18201/mall-portal/home/content
docker compose -f deploy/compose.integration.yml --profile apps down
```
