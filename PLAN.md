# 实施计划（2026-11-30 → 2026-12-20）

目标不是"功能多"，而是**九项硬需求全部可演示、可验证、可讲**：面试官点开链接能登录、能提一张单、
能把它从待受理推到已关闭，能看到 Excel 导出真的带条件过滤。

## 1. 交付形态

```
workorder-platform/
├── backend/                 # Spring Boot 3.5 · JDK 21 · 单 Maven 模块 · mvnw
│   └── src/main/java/.../{auth,ticket,customer,common,infra}
├── frontend/                # Vue3 + Vite + Element Plus + Pinia
├── infra/                   # docker-compose.yml · nginx.conf · mysql init
├── docs/adr/                # 决策记录
├── GLOSSARY.md              # 领域术语（Ticket/Customer/Status/Transition…）
└── PLAN.md
```

后端按**深模块**切，不按"controller/service/mapper"横扫：`ticket` 模块对外只暴露
`TicketService`（提交、指派、流转、查询、导出），状态机、权限判定、乐观锁、时间线全部藏在里面；
`auth` 只负责"这个人是谁"，不判"他能不能"。

## 2. 三周排期

| 周次 | 日期 | 交付 | 出口条件 |
|---|---|---|---|
| W1 | 11/30–12/06 | Maven 骨架、Flyway 建表+种子、JWT 登录与 RBAC、Customer CRUD、Ticket 提交/详情、状态机与 Activity | `./mvnw spring-boot:run` 起得来，Postman/curl 能走完 PENDING→IN_PROGRESS |
| W2 | 12/07–12/13 | 分页条件查询、Excel 导出、统一返回体/全局异常/参数校验、40 条测试、GitHub Actions | `./mvnw verify` 全绿，Actions 有绿勾 |
| W3 | 12/14–12/20 | Vue 页面（登录/工单列表/详情/客户/用户）、docker-compose、PaaS 部署、README 与截图 | 公网地址可登录并完成一次完整流转 |

> 实际从 11/29 就开工，W1 的骨架与文档提前一天落地，把三周里最容易被返工的部分（状态机、鉴权）
> 前置。

## 3. 九项硬需求 → 落点 → 验收

| # | 需求 | 落在哪里 | 怎么验收 |
|---|---|---|---|
| 1 | JWT 鉴权与角色 | `auth`：登录发 token、`JwtAuthenticationFilter`、`@PreAuthorize`；角色守卫在转移表里 | 无 token→401；EMPLOYEE 调管理员接口→403；smoke 脚本断言 |
| 2 | 分页条件查询 | `TicketFilter`（状态/优先级/分类/客户/处理人/关键词/时间区间 + 排序白名单 + 分页边界）+ MyBatis-Plus `Page` | MockMvc 断言 `total`、`records` 长度、非法排序参数被拒 |
| 3 | 状态流转 | `TicketTransition` 枚举表 + 前置条件 + `version` 乐观锁 + `Activity` 时间线 | 参数化测试：5 条合法边通过，12 条非法边 409 |
| 4 | 统一返回体与全局异常 | `ApiResponse<T>`、`ErrorCode`、`@RestControllerAdvice`、`traceId` | MockMvc 断言 400/403/404/409/500 的结构一致 |
| 5 | 参数校验 | Bean Validation + `Create/Update` 分组 + 枚举自定义校验 | 非法 payload→400，`fieldErrors` 有字段级消息 |
| 6 | Excel 导出 | `TicketExportService`，与列表复用同一 `TicketFilter`，流式写出，超过 5000 行返回 400 | 导出后回读断言表头与行数，且筛选条件生效 |
| 7 | docker-compose 一键起库 | `infra/docker-compose.yml`：mysql8 + backend + nginx(frontend)，Flyway 自动建表 | 新机器 `docker compose up -d` 后 smoke 脚本 200 |
| 8 | 可访问部署地址 | Render(后端) + Aiven MySQL + Cloudflare Pages(前端)；VPS 方案备用 | 公网 URL 登录 → 建单 → 流转 → 导出 |
| 9 | 测试与 CI | 30+ JUnit（状态机/服务/导出/JWT/校验）、10+ MockMvc、Actions `build+test` | `./mvnw verify` 与 Actions 双绿 |

## 4. 测试清单（先定数量，再写实现）

| 层 | 数量 | 覆盖点 |
|---|---|---|
| 状态机参数化 | 17 | 5 条合法边 + 12 条非法边（含角色不符、缺 Resolution、无 Agent） |
| TicketService | 6 | 提交、指派、驳回、关闭、重开、并发冲突 |
| Excel 导出 | 4 | 表头、行数、条件过滤、空结果 |
| JWT / 角色守卫 | 4 | 签发解析、过期、越权、无 token |
| 参数校验 | 3 | 必填、枚举非法、长度边界 |
| MockMvc | 10 | 登录、列表分页、详情 404、创建 400、流转 409、导出 content-type、越权 403、客户 CRUD 等 |

## 5. 部署方案

- **主选（零成本、不依赖服务器）**：后端 Docker 镜像上 Render 免费 Web Service；MySQL 用 Aiven 免费
  实例（1GB）；前端静态构建上 Cloudflare Pages，`/api` 反代到后端。
- **备选（更贴近真实交付）**：任意 VPS 上 `docker compose up -d`，Caddy/Nginx 反代 + 自动 HTTPS。
  有服务器时一条命令切换，不改代码。
- 免费实例会冷启动，README 与简历都写明"首次访问约 30 秒唤醒"，并加一个定时保活 workflow。

## 6. 风险与降级

| 风险 | 影响 | 降级 |
|---|---|---|
| 本机无 Docker Desktop | 无法本地验证 compose | 以 GitHub Actions 里 `docker build` + 云端部署验证，本机只跑 `spring-boot:run` |
| 免费 MySQL 连接数少 | 连接池默认值会打满 | HikariCP `maximum-pool-size=3`，profile 区分 |
| Excel 大结果集 OOM | 一次导出把内存打满 | 先 count，超过 5000 行返回 400 + 提示缩小范围；EasyExcel 流式写 |
| 三周时间被课程打断 | 前端来不及 | 前端优先做列表/详情两页，客户页降级为只读 |

## 7. 完成定义（DoD）

1. `./mvnw verify` 绿；Actions 绿；测试数 ≥ 40（当前 81）。
2. 公网地址可登录，能完成"建单 → 指派 → 解决 → 驳回 → 关闭 → 导出"。
3. README 含：架构图、接口表、状态机图、启动方式、演示账号、截图。
4. 简历可写的一句话：*"独立实现 Spring Boot 3 + Vue3 工单系统，声明式状态机与 RBAC，40+ 自动化测试，Docker Compose 一键部署。"*
