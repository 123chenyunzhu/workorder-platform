# 工单与客户管理后台（Workorder Platform）

[English](README.en.md) | 简体中文

一个可以直接演示的**企业级后台系统**：员工提单、客服接单、管理员调度，工单在一条受控的状态机里流转，
全流程有权限校验、乐观锁保护、时间线留痕，并支持按条件导出 Excel。

后端 Spring Boot 3 + MyBatis-Plus + MySQL + Flyway，前端 Vue 3 + Element Plus，
Docker Compose 一条命令起全套，GitHub Actions 跑 101 个自动化测试。

[![CI](https://github.com/123chenyunzhu/workorder-platform/actions/workflows/ci.yml/badge.svg)](https://github.com/123chenyunzhu/workorder-platform/actions/workflows/ci.yml)

---

## 1. 在线体验

**https://workorder-platform-production.up.railway.app**

前后端打在一个镜像里（Spring Boot 同时托管 SPA 与 `/api`），所以只需要一个地址：

| 入口 | 地址 |
|---|---|
| 应用（登录后即是工单列表） | https://workorder-platform-production.up.railway.app |
| 后端 API 文档（Swagger UI） | https://workorder-platform-production.up.railway.app/swagger-ui/index.html |
| 健康检查 | https://workorder-platform-production.up.railway.app/actuator/health |

托管环境说明（都是免费档，值得提前知道）：

- 应用跑在 Railway 免费实例（1 副本，无自定义域名），数据库是 TiDB Cloud Starter（MySQL 兼容，东京）。
- **应用和库跨区**（弗吉尼亚 ↔ 东京），加上免费库会回收空闲连接，冷请求要 10 秒左右建连；
  连续操作时是秒级。真实项目会把应用和库放同一区域，这里是为同时满足“免卡 + 免费”做的取舍。
- 免费实例有额度上限，长期可用性不如绑卡的正式环境；仓库里已备好 `render.yaml`（Render 新加坡）
  和 `deploy/Dockerfile`，换宿主只需要重填环境变量。

演示账号（Flyway 种子数据）：

| 账号 | 密码 | 角色 | 能做什么 |
|---|---|---|---|
| `admin` | `Admin@123` | ADMIN | 全部权限：指派、终止、重开、用户与客户管理 |
| `agent1` | `Agent@123` | AGENT | 接单、给结论、处理自己名下的工单 |
| `agent2` | `Agent@123` | AGENT | 同上，用于演示转派与队列 |
| `employee1` | `Emp@123` | EMPLOYEE | 提单、撤销未受理的单、验收或驳回结论 |
| `employee2` | `Emp@123` | EMPLOYEE | 同上 |

免费实例首次访问约 30 秒冷启动，属正常现象。

## 1.1 界面

登录页（一键填入演示账号）：

![登录](docs/screenshots/01-login.png)

工单列表：条件筛选、分页、导出、新建，全部在一屏内完成。

![工单列表](docs/screenshots/02-ticket-list.png)

工单详情：字段、处理结论、完整时间线，动作按钮由后端 `allowedActions` 驱动（不同角色看到不同按钮）。

![工单详情](docs/screenshots/03-ticket-detail.png)

---

## 2. 九项硬需求与落点

| # | 需求 | 实现位置 | 怎么验证 |
|---|---|---|---|
| 1 | JWT 鉴权与角色权限 | `auth/`：`AuthService` 签发 HS256 token，`JwtAuthenticationFilter` 解析并写入 `SecurityContext`，`SecurityConfig` 定义 URL 级规则，`@PreAuthorize` 做方法级校验 | 不带 token 请求任意 `/api/**` → 401；EMPLOYEE 调 `/api/users` → 403 |
| 2 | 分页 + 多条件查询 | `ticket/TicketFilter`：状态、优先级、分类、客户、处理人、关键词、创建时间区间 + 排序白名单 + 分页边界，一处归一化后翻译成 wrapper；MyBatis-Plus `Page` 分页 | `GET /api/tickets?status=IN_PROGRESS&page=1&size=10`；非法 `status` / `sortBy` / `page` / `size` 一律 400 |
| 3 | 工单状态流转 | `ticket/TicketTransition`：7 条转移边 + 角色守卫 + 前置条件（如 RESOLVE 必须带结论），配 `version` 乐观锁与 `ticket_activity` 时间线 | 详见第 5 节状态机；非法跳转 → 409 / 403 |
| 4 | 统一返回体与全局异常 | `common/ApiResponse`（`code/message/data/traceId`）、`ErrorCode` 枚举、`GlobalExceptionHandler`（`@RestControllerAdvice`）、`TraceIdFilter` 注入 traceId | 任意错误响应结构一致，`traceId` 可用于串联日志 |
| 5 | 参数校验 | Bean Validation + `Create/Update` 分组 + 自定义 `@EnumValue` 枚举校验器 | 传 `{"title":""}` → 400，响应带字段级错误 |
| 6 | Excel 导出 | `ticket/export/TicketExportService`：与列表复用同一 `TicketFilter`，EasyExcel 流式写出；超过 5000 行直接 400，不截断 | 筛选后导出，行数与筛选结果一致 |
| 7 | Docker Compose 一键起 | `infra/docker-compose.yml`：MySQL 8.4 + 后端 + Nginx 前端，含健康检查与启动顺序，Flyway 自动建表灌种子 | 新机器 `docker compose up -d` 即可登录 |
| 8 | 可访问的部署地址 | 单镜像部署到 Railway，数据库用 TiDB Cloud Starter（MySQL 兼容），前后端同源（见第 8 节） | 打开 <https://workorder-platform-production.up.railway.app> 登录 → 建单 → 流转 → 导出 |
| 9 | 自动化测试与 CI | 101 个测试（含 14 个 MockMvc），GitHub Actions `./mvnw -B verify` + `docker compose config` + `docker build` | 见 Actions 徽章；本地 `cd backend && ./mvnw verify` |

---

## 3. 技术栈

**后端**：JDK 21 · Spring Boot 3.5 · Spring Security · MyBatis-Plus 3.5（分页插件 + 乐观锁 + 逻辑删除）·
MySQL 8.4 · Flyway（版本化迁移）· jjwt 0.13 · EasyExcel 4 · springdoc-openapi · JUnit 5 + Mockito + MockMvc

**前端**：Vue 3.5 · Vite 5 · Element Plus 2.8 · Pinia · Vue Router 4 · axios（统一拦截器处理 401/403/400/409）

**工程**：Maven Wrapper · 多阶段 Docker 构建（非 root 运行）· Nginx · GitHub Actions

---

## 4. 架构

```
┌──────────────────────────── 浏览器 ────────────────────────────┐
│  Vue3 + Element Plus（Pinia 存 token/用户，axios 统一错误处理） │
└───────────────────────────┬────────────────────────────────────┘
                            │  /api/**  Authorization: Bearer <JWT>
┌───────────────────────────▼────────────────────────────────────┐
│ Spring Boot                                                      │
│                                                                  │
│  TraceIdFilter → JwtAuthenticationFilter → Controller            │
│                                    │                             │
│        ┌───────────────────────────┼──────────────────┐          │
│        │ auth                      │ ticket           │ customer │
│        │ 「这个人是谁」            │ 「这张单能怎么动」│ 主数据   │
│        │ 登录/签发/解析/角色       │ 状态机·权限·乐观锁│ CRUD     │
│        └───────────────────────────┴──────────────────┘          │
│                     common：ApiResponse / ErrorCode / 全局异常    │
└───────────────────────────┬────────────────────────────────────┘
                            │ MyBatis-Plus
┌───────────────────────────▼────────────────────────────────────┐
│ MySQL 8.4（Flyway 管理 DDL 与种子数据）                          │
│ sys_user · customer · ticket · ticket_activity                   │
└──────────────────────────────────────────────────────────────────┘
```

模块按**业务域**切，不按 `controller/service/mapper` 横扫：

- `ticket` 是深模块：对外只暴露 `TicketService` + 查询/导出入口，状态机、角色守卫、乐观锁、时间线全部藏在模块内部。
  新增一条流转 = 在 `TicketTransition` 加一行枚举 + 一组测试，service 不改。
- `auth` 只回答「这个人是谁」，不回答「他能不能做这件事」——授权判断归属各自领域（工单转移表、controller 上的 `@PreAuthorize`）。
- `common` 收敛跨域横切关注点：统一返回体、错误码、全局异常、traceId、自定义校验注解。

设计记录见 [`docs/adr/0001-explicit-ticket-transition-table.md`](docs/adr/0001-explicit-ticket-transition-table.md)，
术语表见 [`GLOSSARY.md`](GLOSSARY.md)。

---

## 5. 状态机

```mermaid
stateDiagram-v2
    [*] --> PENDING: 员工提交
    PENDING --> IN_PROGRESS: CLAIM（AGENT/ADMIN 接单或指派）
    PENDING --> CANCELLED: CANCEL_PENDING（报单人/ADMIN）
    IN_PROGRESS --> RESOLVED: RESOLVE（AGENT/ADMIN，必须写结论）
    IN_PROGRESS --> CANCELLED: CANCEL_IN_PROGRESS（仅 ADMIN）
    RESOLVED --> CLOSED: CONFIRM（报单人/ADMIN 验收）
    RESOLVED --> IN_PROGRESS: REJECT（报单人驳回结论）
    CLOSED --> IN_PROGRESS: REOPEN（仅 ADMIN）
    CANCELLED --> [*]
    CLOSED --> [*]
```

| 动作 | 起点 → 终点 | 允许角色 | 前置条件 |
|---|---|---|---|
| `CLAIM` | PENDING → IN_PROGRESS | AGENT / ADMIN | 未指派人时需带 assigneeId |
| `CANCEL_PENDING` | PENDING → CANCELLED | EMPLOYEE / ADMIN | 仅报单人本人（ADMIN 除外） |
| `RESOLVE` | IN_PROGRESS → RESOLVED | AGENT / ADMIN | 必须提交 resolution 文本 |
| `CANCEL_IN_PROGRESS` | IN_PROGRESS → CANCELLED | ADMIN | — |
| `CONFIRM` | RESOLVED → CLOSED | EMPLOYEE / ADMIN | 仅报单人本人（ADMIN 除外） |
| `REJECT` | RESOLVED → IN_PROGRESS | EMPLOYEE / ADMIN | 必须提交驳回说明 |
| `REOPEN` | CLOSED → IN_PROGRESS | ADMIN | — |

> 转移表 `TicketTransition.between(from, to)` 是唯一事实来源；service 不写 `if (status == ... && role == ...)`。
> 详情接口返回 `allowedActions`，前端据此渲染按钮，前后端权限口径一致。

并发安全：`ticket` 表带 `version` 列，更新走 MyBatis-Plus 乐观锁插件。两人同时推进同一张单，后者收到 409
「数据已被修改，请刷新」，不会出现状态覆盖。

---

## 6. 接口一览

统一返回体：

```json
{ "code": 0, "message": "ok", "data": { }, "traceId": "8f3c1d2e" }
```

| 方法 | 路径 | 说明 | 权限 |
|---|---|---|---|
| POST | `/api/auth/login` | 登录，返回 JWT + 用户信息 | 匿名 |
| GET | `/api/auth/me` | 当前登录人 | 已登录 |
| GET | `/api/tickets` | 分页条件查询（status/priority/category/customerId/assigneeId/keyword/createdFrom/createdTo/sortBy/sortDir） | 已登录（EMPLOYEE 仅见自己提的单） |
| GET | `/api/tickets/{id}` | 详情：字段 + 时间线 + allowedActions | 已登录 |
| POST | `/api/tickets` | 提交工单 | 已登录 |
| POST | `/api/tickets/{id}/assign` | 指派 / 认领 | AGENT / ADMIN |
| POST | `/api/tickets/{id}/transitions` | 状态流转（`targetStatus` + `resolution` / `note`） | 按转移表 |
| POST | `/api/tickets/{id}/comments` | 追加评论（写入时间线） | 已登录 |
| GET | `/api/tickets/export` | 按同一组筛选条件导出 Excel | AGENT / ADMIN |
| GET/POST/PUT | `/api/customers`、`/api/customers/{id}` | 客户主数据（软删除，不物理删） | 查询已登录，写 ADMIN |
| GET/POST/PUT | `/api/users`、`/api/users/{id}` | 用户管理 | ADMIN |
| GET | `/actuator/health` | 健康检查（compose / 平台探针） | 匿名 |
| GET | `/swagger-ui.html` | 在线接口文档 | 匿名 |

错误码约定：`400` 参数/业务校验失败（带 `data` 字段级错误）、`401` 未认证、`403` 无权限、
`404` 资源不存在、`409` 状态冲突或并发冲突、`500` 未预期异常（只回 traceId，不泄漏堆栈）。

---

## 7. 本地运行

### 方式一：Docker Compose（推荐，一条命令起库 + 后端 + 前端）

```bash
cd infra
cp .env.example .env          # 按需改密码 / JWT 密钥
docker compose up -d --build
```

- 前端 http://localhost:8081
- 后端 http://localhost:8080 ，Swagger http://localhost:8080/swagger-ui.html
- MySQL 暴露在 3306，首次启动 Flyway 自动建表并灌入演示数据

### 方式二：本地开发（IDE + 本机 MySQL）

```bash
# 1. 建库
mysql -uroot -p -e "CREATE DATABASE workorder DEFAULT CHARSET utf8mb4;"
mysql -uroot -p -e "CREATE USER 'workorder'@'%' IDENTIFIED BY 'workorder'; GRANT ALL ON workorder.* TO 'workorder'@'%';"

# 2. 起后端（Flyway 自动迁移）
cd backend && ./mvnw spring-boot:run

# 3. 起前端
cd frontend && npm install && npm run dev   # http://localhost:5173，/api 代理到 8080
```

主要环境变量（都有本地默认值，生产必须覆盖 `JWT_SECRET`）：

| 变量 | 说明 | 默认 |
|---|---|---|
| `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` | 数据源 | `jdbc:mysql://localhost:3306/workorder` / `workorder` / `workorder` |
| `JWT_SECRET` | HS256 密钥，≥32 字节 | 本地开发用占位值 |
| `JWT_TTL` | token 有效期（ISO-8601） | `PT8H` |
| `CORS_ALLOWED_ORIGINS` | 允许的前端源，逗号分隔 | `http://localhost:5173,http://localhost:4173` |
| `DB_POOL_SIZE` | HikariCP 最大连接数 | `10`（免费实例建议 `3`~`5`） |
| `DB_CONNECTION_TIMEOUT` | 取连接超时（毫秒），跨区托管库要放宽 | `10000`（云上建议 `60000`） |
| `SERVER_PORT` / `PORT` | 应用端口，平台注入 `PORT` 时优先用它 | `8080` |

---

## 8. 部署

实际形态：**单个 Docker 镜像（Spring Boot 托管 SPA + API）+ 托管 MySQL（TiDB Cloud Starter）+ Render/Railway 之类容器平台**，
零服务器运维。

`deploy/Dockerfile` 三段构建：Node 构建前端 → Maven 打包后端（把 `dist` 拷进 `classpath:/static`）→ JRE 运行时。
镜像里只有一个进程、一个端口，前端不再需要单独的静态托管和 CORS 配置；`SpaFallbackConfig` 把未命中的前端路由回落到 `index.html`，
`SecurityConfig` 里 `/api/**` 仍需登录、其余 GET 放行。

线上这套的部署步骤（都已在本仓库里配好）：

1. 数据库：TiDB Cloud Starter 建实例（AWS 东京，免费 5GiB / 50M RU，无需信用卡），
   控制台 Connect 面板拿 `host/port/user/password`（公共端点强制 TLS），
   用 JDBC 执行一次 `CREATE DATABASE workorder`，表结构交给应用启动时的 Flyway。
2. 容器平台：Railway / Render 新建服务，指向本仓库，构建用 `deploy/Dockerfile`（`railway.json`、`render.yaml` 已写好）。
3. 注入环境变量（见第 7 节），`DB_URL` 形如
   `jdbc:mysql://<host>:4000/workorder?sslMode=REQUIRED&serverTimezone=UTC&characterEncoding=UTF-8`；
   端口用平台注入的 `PORT`，健康检查 `/actuator/health`，再生成域名即可。
4. 跨区部署要留意：免费托管库会回收空闲连接，而 TLS 建连本身要几秒，
   所以 `DB_CONNECTION_TIMEOUT` 要放宽（本仓库默认 10s，云上实测给到 60s 更稳），并把 Hikari 的
   `minimum-idle`、`keepalive-time` 调大，尽量让连接池保持热连接。
5. 另一条路：任意 VPS 上 `docker compose up -d` + Caddy/Nginx 反代自动 HTTPS，不改一行代码。

### 迁移失败怎么修（真实踩过的坑）

容器在迁移途中被杀掉，`flyway_schema_history` 会留下一条 `success = 0` 的记录，之后**每次启动都在校验阶段直接失败**，应用连启动的机会都没有：

```text
FlywayValidateException: Detected failed migration to version 3 (ticket idempotency)
```

修法是把失败记录清掉再重放。本仓库留了一个开关，只在 `flyway-repair` profile 下生效：

```bash
# 临时把它加进环境变量，部署一次；起来之后把这个变量删掉再部署
SPRING_PROFILES_ACTIVE=flyway-repair
```

它做的是 `flyway.repair()` → `flyway.migrate()`。**不要长期留着**：自动 repair 会把真正的 schema 漂移一起抹平，那时候问题只会更晚暴露。

这次事故还牵出一个环境差异：`V3` 原本写成的是一条 `ALTER TABLE ... ADD COLUMN ..., ADD UNIQUE KEY (...client_request_id...)`，
MySQL 8 接受，**TiDB 报 `Error 1072 column does not exist: client_request_id`**（同一条 ALTER 里不能给刚加的列建索引）。
现在拆成了三条独立语句。教训是本地 Docker Compose 跑得过，不代表线上那个引擎也跑得过。

---

## 9. 测试

```bash
cd backend && ./mvnw verify
```

当前 **101 个测试全绿**（`Tests run: 101, Failures: 0, Errors: 0`）：

| 测试类 | 数量 | 覆盖 |
|---|---|---|
| `TicketTransitionTest` | 27 | 7 条合法边、非法边、角色守卫、终态判定 |
| `TicketServiceTest` | 11 | 提交、单号唯一性（跨 1 万单不撞号）、指派、结论必填、驳回、关闭、重开、乐观锁冲突、时间线 |
| `TicketFilterTest` | 15 | 参数归一化、枚举/排序/分页越界一律 400、关键词去空白、数据边界进 WHERE、导出口不分页 |
| `TicketPresenterTest` | 5 | 整页批量取名（一次查库）、时间线操作人补齐、可执行动作由策略算、空列表不查库 |
| `TicketAccessPolicyTest` | 12 | 数据边界、可见性、归属校验、指派/改派规则、各角色可执行动作 |
| `JwtServiceTest` | 4 | 签发解析、过期、篡改、角色声明 |
| `JwtAuthenticationFilterTest` | 4 | 带 token / 无 token / 非法 token / 停用账号的旧 token 不建登录态 |
| `CustomerServiceTest` | 4 | 创建、更新、软删除、名称唯一 |
| `TicketExcelRowTest` | 2 | 字段映射、枚举中文化 |
| `TicketExportServiceTest` | 2 | EasyExcel 写出后回读校验行数与单元格 |
| `TicketControllerTest` | 11 | MockMvc：登录态、分页、非法枚举/排序/页大小 400、详情 404、创建 400、流转 403/409、导出 Content-Type |
| `AuthControllerTest` | 3 | MockMvc：登录成功、密码错误、`/me` |
| `ApplicationContextTest` | 1 | 整个 bean 图装配一次（H2 内存库 + 关 Flyway），挡住「单测绿、线上起不来」的装配顺序问题 |

CI（`.github/workflows/ci.yml`）：`backend` job 跑 `./mvnw -B verify` 并上传 surefire 报告；
`docker` job 校验 `docker compose config` 并真实构建后端镜像。

除单元/切片测试外，本地已按真实链路做过一次端到端冒烟（JDK 21 + MySQL 协议数据库，Flyway 自动建表灌种子）：

| 场景 | 结果 |
|---|---|
| 员工建单 → 处理人接单 → 提交结论 → 报单人验收 | `PENDING → IN_PROGRESS → RESOLVED → CLOSED`，时间线 4 条记录 |
| 无 token 访问 `/api/tickets` | `401` |
| 员工访问 `/api/users` | `403` |
| 已关闭工单再次流转 | `409` |
| 空标题 + 非法枚举建单 | `400`（带字段级错误） |
| 按 `status=PENDING` 导出 | `200`，`application/vnd.openxmlformats…`，xlsx 4 KB |

### 线上冒烟（`scripts/smoke.mjs`）

单元测试证明代码对，但证明不了"部署出来的那一份还能用"。`scripts/smoke.mjs` 拿真实 HTTP 打一遍已经上线的实例，16 条**只读**检查（不建单、不流转，避免往演示数据里堆垃圾）：

```bash
BASE_URL=https://workorder-platform-production.up.railway.app node scripts/smoke.mjs
node scripts/smoke.mjs 登录          # 也可以只跑匹配关键词的用例
```

覆盖的是契约而不是实现：分页上限 100、排序白名单、枚举校验、关键词筛选真的生效、详情带 `allowedActions` 与时间线、报单人看不到别人的单（403）、导出是真正的 xlsx（校验 zip 魔数，光看 Content-Type 会把错误页当成功）、无 token 401。失败信息里带 `traceId`，直接拿去后台日志定位。

`health` 那一条自带重试（免费实例冷启动、跨境链路抖动），其余用例失败就是真失败——不重试，避免把偶发挂掉洗成绿。

它由 `.github/workflows/smoke.yml` 每天 09:00（北京时间）自动巡一轮：`cron '0 1 * * *'`，`concurrency` 串行、不取消进行中的一轮，`SMOKE_COLDSTART_RETRIES=10` 给免费实例冷启动留足余量。也支持手动触发（Actions → Smoke → Run workflow），`base_url` 输入默认线上地址，部署完填当次地址验一把。

不跟着 push 触发，是因为线上是手动重部署的——代码先进仓库、镜像再上线，push 那一刻打到的还是旧版本，跑绿了也不能说明新版本没问题。

> 说明：这份 workflow 是走 GitHub 网页上传的。本地推送用的 token 只有 `repo` 作用域，GitHub 会直接拒绝经 API 写 `.github/workflows/*`（`POST /git/trees` 带该路径返回 404，同一请求换成别的路径就 200）。

2026-12-01 对线上跑：**16 / 16 通过，25.5s**（本地直连打线上）。同日在 Actions 里手动触发了一轮：**16 / 16，19.1s**，job 全程 27s。

---

## 10. 目录结构

```
workorder-platform/
├── backend/
│   ├── src/main/java/com/workorder/
│   │   ├── common/      # ApiResponse、ErrorCode、全局异常、traceId、@EnumValue 校验
│   │   ├── auth/        # 用户、角色、JWT、SecurityConfig、/auth 与 /users 接口
│   │   ├── customer/    # 客户主数据
│   │   ├── ticket/      # 工单聚合：状态机、时间线、查询、导出
│   │   └── infra/       # MyBatis-Plus 配置、Clock Bean
│   ├── src/main/resources/
│   │   ├── application.yml
│   │   └── db/migration/ # V1__schema.sql、V2__seed.sql
│   ├── src/test/java/    # 101 个测试
│   └── Dockerfile
├── frontend/            # Vue3 + Vite（登录/工单列表/工单详情/客户/用户）
├── scripts/smoke.mjs    # 线上只读冒烟（Node 20，无依赖）
├── .github/workflows/   # ci.yml（单测 + 镜像构建）、smoke.yml（每天巡检线上）
├── infra/docker-compose.yml
├── docs/adr/            # 架构决策记录
├── GLOSSARY.md          # 领域术语
└── PLAN.md              # 排期、验收标准与风险
```

---

## 11. 一些实现取舍

- **状态机用显式转移表**，而不是在 service 里堆 `if/else`：新增流转只改枚举，测试参数化覆盖，前端按钮由后端 `allowedActions` 驱动。
- **「谁能看、谁能动」收在一个策略模块**（`TicketAccessPolicy`）：数据边界、可见性、归属、指派/改派规则只有一处，service 里不再出现 `if (role == ...)`；`allowedActions` 也由它算。
- **工单号 `WO-yyyyMMdd-0001` 用插入后回填**：先拿自增 id 再拼单号，回填走不带 version 条件的 `LambdaUpdate`，避免打乱乐观锁版本。
- **导出与列表共用 `TicketFilter`**：所见即所导，不会出现"筛了却导出全量"的经典 bug；超过 5000 行直接拒绝而不是截断。
- **`PageResult` 与 MyBatis-Plus `IPage` 解耦**：对外契约不随 ORM 变化。
- **响应体带 `traceId`**：前端弹错时让用户报 traceId，后端按 `%X{traceId}` 直接定位日志。
- **Element Plus 按需注册**：只注册模板里用到的 31 个组件与 3 个图标，样式也只引 `theme-chalk/base.css` + 对应 `el-*.css`。首包 JS 1.29 MB → 701 KB，CSS 365 KB → 178 KB。代价是新增组件要同时补 `main.js` 里的组件清单和样式清单。
- **窄屏不做响应式表格，直接换了一套呈现**：≤768px 时表格隐藏、改成卡片列表（单号+状态+标题+优先级/分类/客户/处理人+时间），高级筛选收进「筛选」按钮、按钮上带已启用项计数，侧边栏换成底部标签栏，桌面端布局一行不动。理由是六列表格在 375px 下横向滚动必然难用，而卡片能一屏看到一条工单的全部关键字段。

## 12. 已知限制

- 未做附件上传、SLA 计时钟、邮件通知、审批流（`GLOSSARY.md` 的「明确不做」里已列出）。
- 免费托管实例会冷启动，首屏可能等待 30 秒左右；自查或演示前先打一次 `/actuator/health` 预热（`docs/DEMO.md` 第 0 步写了具体怎么确认"真的活着"，只看首页 200 会被缓存骗）。
- 前端路由已按页面 `import()` 分割，剩余 701 KB 主要是 Vue/Element Plus/Router 运行时，单页应用难再显著压缩。
- 窄屏适配（≤768px）已做，但没有在真机上验证：iOS Safari 的软键盘、`100vh` 与 `env(safe-area-inset-*)` 行为未实测，只在桌面浏览器的视口模拟（320/375/390/768）下逐页看过。

## 13. 面试速答

**简历里可以这么写**

> 独立实现 Spring Boot 3 + Vue3 的企业工单系统：显式状态转移表 + 角色守卫 + 乐观锁保证流转正确性，
> 统一返回体与全局异常、参数校验、分页条件查询、Excel 导出（与列表共用查询对象），
> 101 个自动化测试（含 14 个 MockMvc），Docker Compose 一键起全套，GitHub Actions 持续集成。

**五个高频追问**

| 问题 | 一句话答案 | 展开在哪 |
|---|---|---|
| 状态机为什么不用 if/else？ | 七条边是可穷举的，写成表后新增流转只改一行枚举，测试按边参数化，service 不再散落判断 | `TicketTransition`、`docs/adr/0001` |
| 乐观锁冲突用户看到什么？ | `updateById` 返回 0 → 抛 409「已被他人修改，请刷新」，前端弹提示并保留当前输入 | `TicketService.updateOrConflict` |
| 为什么用 `WO-yyyyMMdd-0001` 这种单号？ | 业务上要人类可读、按天可排序；先插库拿自增 id 再回填，回填不夹带 version 条件，避免破坏乐观锁 | `TicketService.submit` |
| 导出和列表怎么保证一致？ | 两个入口都从同一个 `TicketFilter` 生成 wrapper，导出只是不分页；先 count，超过 5000 行返回 400，EasyExcel 流式写 | `TicketFilter`、`TicketExportService` |
| JWT 无状态怎么做登出？ | 前端清 token + 服务端短 TTL（8h）；要强登出就加一份 token 黑名单或改 refresh token 方案 | `JwtService`、README 第 7 节 |

**演示脚本**见 [`docs/DEMO.md`](docs/DEMO.md)（含 3 分钟版与 90 秒版）。
