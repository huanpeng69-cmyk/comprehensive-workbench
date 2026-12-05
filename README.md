# 综合管理工作台 · Comprehensive Workbench

> 面向组织内部的统一管理工作台：把**人力、办公室、党建、工会**四大场景收敛到一个入口，统一承载待办、流程、消息、权限与数据；并在此之上内置一层**可审计的 AI 智能体**——工具调用、流式输出、权限校验与链路留痕都在服务端完成。
> Unified internal ops workbench — HR / Office / Party / Union — with one entry point for todos, workflows, messaging, auth and data, plus an auditable AI agent layer (tool calling, streaming, authorization, traceability).

[![License: MIT](https://img.shields.io/badge/license-MIT-green.svg)](LICENSE)
[![Frontend](https://img.shields.io/badge/frontend-Vue%203%20%2B%20TS-42b883.svg)](web/)
[![Backend](https://img.shields.io/badge/backend-Spring%20Boot%203.3-6db33f.svg)](server/)
[![Tests](https://img.shields.io/badge/backend%20tests-307%20unit%20%2B%2034%20integration-brightgreen.svg)](server/)

---
## 当前版本亮点 / Latest Update

- **页面级 AI 助手**：全局侧栏读取当前页面上下文和字段 schema，支持业务数据白名单查询与 `parse_form_fill`，先生成草稿，用户仍通过页面原有保存按钮落库。
- **文档自动填表**：上传 `txt / md / csv / docx / xlsx / pdf`，服务端只读提取正文，结合当前页面字段白名单生成结构化草稿。
- **多租户基础**：V23 建立默认租户、13 张业务表的 `tenant_id NOT NULL` 和回填约束，保留公司与项目部的数据范围和审计边界。
- **当前验证**：后端 307 个单元测试 + 34 个 PostgreSQL/Testcontainers 集成测试全绿，前端 `vue-tsc` 与 Vite 构建通过。

## 1. 产品定位 / Positioning

**综合管理工作台 = 统一入口 + 统一待办 + 统一流程 + 统一数据 + 统一服务。**

它不替代已有的专业系统（HR / 财务 / OA / 档案），而是优先建设跨部门的工作入口、流程编排、事项协同与管理驾驶舱；涉及薪资核算、财务记账、档案原件等专业能力时，通过接口或链接与权威系统衔接。

核心设计原则：

- **业务统一**：四大模块共享组织、人员、角色、流程与消息基础能力。
- **一次采集、多处使用**：人员、部门、岗位、事项等基础数据尽量复用。
- **流程可追踪**：每个申请、审批、办理、归档事项都可查询当前状态与责任人。
- **权限最小化**：按组织、角色、岗位、数据敏感级别授权，默认不越权。
- **先实用、后智能**：先解决高频事项与数据断点，再逐步引入智能辅助。

---

## 2. 四大模块能力矩阵 / Capability Matrix

| 模块 | 核心能力 | 关键闭环 |
|---|---|---|
| **人力管理** | 组织/人员花名册、四类用工形式台账（正式/临时/外聘/返聘）、工资期间·批次·工资条·异议、请假/出差/加班/证明申请 | 工资条发布 → 员工查阅 → 异议反馈 → 管理员回复留痕 |
| **办公室管理** | 通知公告（发布回执）、写作台（模板/协同/版本/审核）、公文（上行文·下行文·会议纪要 + 文号自动生成）、会议预约与任务、用印、公务接待三联单（A/B/C 分类审批）、值班与食堂月报 | 会议预约 → 签到 → 纪要 → 任务拆解 → 责任人办理 → 验收归档 |
| **党建管理** | 党员/组织台账、组织生活（计划·签到·纪要·归档）、党费季度明细与封顶规则、学习记录、活动经费审批 | 组织生活「计划—通知—签到—材料—纪要—归档」闭环 |
| **工会管理** | 会员台账、活动报名/签到/反馈、福利与帮扶登记、慰问金审批发放、节日福利签收、意见提案闭环 | 提案提交 → 分类 → 转办 → 答复 → 满意度评价 |
| **平台能力** | 统一待办中心、统一消息中心、统一流程中心（可视化配置 + 按角色/金额/敏感等级路由）、统一文件与附件、全局搜索、数据中心（驾驶舱/报表） | 跨模块复用，事项统一进入待办并可催办/转办/加签 |
| **AI 与治理** | 企业知识库对话（SSE 流式）、AI 智能体（工具调用循环）、治理中心（审计日志 + 我的记忆）、全链路 traceId | 提问 → 检索 / 工具调用 → 审计留痕 → 可按 traceId 复盘 |

> 审计整改与自查是四大模块共有的闭环场景，统一沉淀为「问题—任务—证据—销号」台账。

---

## 3. 技术栈 / Tech Stack

### 前端 Frontend
| 领域 | 选型 |
|---|---|
| Web 框架 | Vue 3 + TypeScript |
| 构建工具 | Vite |
| UI 组件 | Element Plus |
| 状态管理 | Pinia |
| 图表 | ECharts |
| 表格/导出 | xlsx |
| 路由 | vue-router |

### 后端 Backend
| 领域 | 选型 |
|---|---|
| 语言/框架 | Java 17 + Spring Boot 3.3.5 |
| 数据访问 | Spring Data JPA |
| 接口 | REST 为主，SSE 用于消息/进度推送 |
| 权限 | Spring Security + 方法级 `@PreAuthorize` + RBAC/数据权限 |
| 校验 | Bean Validation |
| 构建 | Maven（`mvn -DskipTests package`） |

### 数据与基础设施 Data & Infra
| 领域 | 选型 |
|---|---|
| 关系数据库 | PostgreSQL 16 |
| 缓存 | Redis 7（带 `requirepass`） |
| 对象存储 | 兼容 S3 / MinIO（预留） |
| 部署 | Docker Compose 起步，后续可迁 Kubernetes |
| 监控 | 健康检查 + 日志 + 指标 |

### 大模型能力 AI（可插拔 + 可治理）

模型接入走 OpenAI-compatible 协议，**业务代码不绑定任何 SDK**：`workbench.ai.base-url / model / api-key` 决定指向哪家供应商，可随时换成国产模型或私有部署。已落地的能力：

| 工具调用循环 | 模型可调用受控业务查询与 `parse_form_fill`，统一入口最多 6 轮，带角色、公司/项目范围、超时、失败隔离与取消传播 |
| 页面上下文 | 全局侧栏读取当前页面可见快照、页面 schema 与可编辑字段白名单；敏感字段默认排除 |
| 文档自动填表 | `txt / md / csv / docx / xlsx / pdf` 只读提取正文，注入当前页面 schema，生成结构化草稿 |
| 草稿优先 | AI 只暂存并预览字段，点击“填入当前页面草稿”后仍由用户检查，业务保存按钮才落库 |
| 流式输出 | SSE 推送 `message` / `tool_call` / `tool_result` / `done` / `error`；决策轮本身也是流式，`tool_calls` 分片按 index 归并 |
| 上下文预算 | 历史按字符预算从最旧淘汰、保留连续后缀，最新一条无条件保留，发生省略时显式告知模型 |
| 密钥保护 | 模型密钥在库中以 `ENC(...)` 密文存储，口令来自 `WORKBENCH_AI_CRYPTO_KEY`；未配置时拒绝保存新密钥，而不是静默回退明文 |
| 权限与留痕 | AI 入口是独立权限点；业务工具经过资源/字段/行数白名单，每次工具调用写审计表，可按 traceId 回溯 |

---

## 4. 架构 / Architecture

推荐路线：**前后端分离的模块化单体应用，后端按领域模块组织，内部采用接口层—应用层—领域层—基础设施层—数据层分层；外部系统通过集成层接入；大模型通过独立 AI Gateway/Adapter 接入。**

### 4.1 分层架构 / Layered Architecture

![分层架构](docs/images/architecture-layers.png)

1. **访问与展现层** — 页面/表单/图表/编辑器；不承载业务规则（PC Web / 移动 H5 / 企业微信·钉钉入口）。
2. **接口与接入层** — 把外部请求转换为内部用例；统一身份、权限与错误格式（API Controller / BFF / 统一认证 / 参数校验 / 限流 / 防重提交）。
3. **应用服务层** — 编排业务步骤、事务边界与权限校验；不直接写 SQL（统一待办 / 流程编排 / 工资批次 / 写作任务 / 活动报名 / 会议预约）。
4. **领域业务层** — 业务实体、状态流转、规则与领域约束；模块内高内聚（人力 / 工资 / 办公室 / 写作台 / 党建 / 工会 / 协同中心）。
5. **基础设施层** — 通用技术能力；通过接口隔离具体供应商（权限 / 消息 / 文件 / 搜索 / 报表 / 调度 / 审计 / AI 适配层）。
6. **数据与外部系统层** — 明确谁是权威来源；不复制不必要的专业数据（PostgreSQL / Redis / 对象存储 / 搜索引擎 / HR·薪资·财务·OA / 模型供应商）。

> 编码约束：Controller 不包含核心业务规则与 SQL；应用服务调用领域对象完成状态变化、调用仓储接口读写、调用端口但不依赖具体厂商 SDK；所有模块通过应用服务或事件协作，**禁止跨模块直接访问对方数据库表**。

### 4.2 领域模块映射 / Module Map

![模块映射](docs/images/module-map.png)

后端按业务边界拆分为领域模块（如 `hr` / `office` / `party` / `union` / `workflow` / `identity` / `audit` …），每个模块内部保持 `api / application / domain / infrastructure` 结构。

模块依赖规则（节选）：

- `payroll` 可读取 `identity` 的人员/组织引用，但不复制完整人员主数据；
- 所有业务模块按 `project`（项目部）做数据隔离，跨项目部查询需显式授权；
- `writing` 可调用 `workflow` 发起审核，但不直接修改 workflow 表；
- `party` 与 `union` 复用人员主数据，分别维护党员/会员业务属性。

### 4.3 统一状态模型 / Unified State Model

![状态模型](docs/images/state-model.png)

所有可流转事项统一支持：

`草稿 → 已提交 → 审批中 → 退回修改 / 审批通过 → 办理中 → 待反馈 → 已完成 → 已归档`

必要时支持：`撤回、作废、驳回、转办、加签、催办、挂起`。

### 4.4 安全边界 / Security Boundaries

- 前端不能绕过后端直接访问数据库或模型供应商；
- 工资、党员、帮扶、敏感材料有独立数据权限策略与字段脱敏；
- AI 处理前有权限校验、敏感标记与审计记录；
- 关键导入、导出、发布、审批操作具备幂等与日志；
- 数据库与缓存仅绑回环地址（`127.0.0.1`），不暴露到局域网。

---


## 5. 界面截图 / Screenshots

![工作台首页](docs/screenshots/home-latest.png)

> 工作台首页：统一导航、待办/流程/工资/公告指标和个人工作入口。

![人员花名册](docs/screenshots/staff-roster-latest.png)

> 人员花名册：组织人员台账、数据范围筛选和业务操作入口。

![页面级 AI 文档填表](docs/screenshots/ai-form-fill-latest.png)

> 页面级 AI：上传文档后读取当前页面 schema，返回待填草稿；页面原有保存按钮仍是最终落库入口。

---

## 6. 快速开始 / Quick Start

### 环境要求
- JDK 17
- Node.js 18+
- Docker Desktop（用于本地 PostgreSQL + Redis）
- Maven 3.9+（或用仓库自带的 `./mvnw`）

### 方式 A：分步启动（推荐理解结构）

```bash
# 1) 后端：准备密码并启动数据库
cd server
cp config/application.example.yml config/application.yml   # 按需覆盖默认值
echo "WORKBENCH_DB_PASSWORD=请改成你自己的密码" > .env
echo "WORKBENCH_REDIS_PASSWORD=请改成你自己的密码" >> .env
echo "WORKBENCH_AI_CRYPTO_KEY=请改成你自己的随机长串" >> .env   # 可选：启用模型密钥加密存储
docker compose up -d                       # 启动 PostgreSQL(5432) + Redis(6379)
mvn -DskipTests package                    # 构建 jar -> target/workbench-server-0.1.0.jar
java -jar target/workbench-server-0.1.0.jar   # 后端监听 :8081

# 2) 前端（另开终端）
cd web
npm install
npm run dev                                # 前端监听 :5173
```

打开浏览器访问 <http://localhost:5173>。

### 方式 B：Windows 一键启动

已内置 `start-workbench.bat`（幂等、可重复运行）：先启动 Docker 数据库，等待 PostgreSQL 就绪，再启动后端（`:8081`）与前端（`:5173`）。**要求已用方式 A 第 1 步构建好 jar，且 Docker Desktop 处于 running 状态。**

### 演示账号 / Demo Accounts

种子数据写入下列演示账号（管理员密码 **`Admin@2026`**，业务演示账号密码统一为 **`Workbench@2026`**，仅演示环境）：

| 用户名 | 姓名 | 角色 | 项目部 |
|---|---|---|---|
| `chenguodong` | 陈国栋 | 项目经理 | 云岭项目部 |
| `limingyuan` | 李明远 | 项目经理 | 云岭项目部 |
| `fangjing` | 方静 | 人力管理员 + 财务 | 云岭项目部 |
| `wanghaitao` | 王海涛 | 普通员工 | 云岭项目部 |
| `zhaoqiming` | 赵启明 | 普通员工 | 云岭项目部 |
| `wujunjie` | 吴俊杰 | 普通员工 | 江湾项目部 |

> ⚠️ 部署到任何共享环境前，请务必修改默认口令，并参考 [docs/安全加固说明.md](docs/安全加固说明.md) 处理剩余风险项（首次登录强制改密、HTTPS、JWT 吊销等）。

---

## 7. 项目结构 / Project Structure

```
综合管理工作台/
├─ web/                      # 前端（Vue 3 + TS + Vite + Element Plus + ECharts）
│  ├─ src/
│  │  ├─ api/                # 接口封装
│  │  ├─ mock/               # 演示用合成数据（已脱敏）
│  │  ├─ stores/             # Pinia 状态
│  │  ├─ views/              # 页面（hr / office / party / union / 协同中心 / 系统管理）
│  │  └─ components/
│  └─ package.json
├─ server/                   # 后端（Spring Boot 3.3.5 + JPA + PostgreSQL + Redis）
│  ├─ src/main/java/com/workbench/
│  │  ├─ identity/           # 用户、组织、角色、数据范围
│  │  ├─ hr/ office/ party/ union/ workflow/ ...   # 领域模块（api/application/domain/infrastructure）
│  │  └─ ...
│  ├─ src/main/resources/application.yml
│  ├─ config/                # application.example.yml（gitignore 外的示例配置）
│  ├─ docker-compose.yml     # PostgreSQL + Redis（仅绑回环）
│  └─ pom.xml
├─ docs/
│  ├─ images/                # 架构图（SVG 源 + PNG）
│  ├─ screenshots/           # 最新页面截图（首页 / 花名册 / AI 文档填表）
│  ├─ decisions/             # 架构决策记录（AI、治理、多单位、多租户）
│  ├─ 安全加固说明.md
│  └─ 侧边栏折痕-根因与防再犯检查.md
├─ 综合管理工作台产品需求文档.md
├─ 综合管理工作台技术方案与架构分层说明.md
├─ 综合管理工作台业务调研与需求修订说明.md
├─ start-workbench.bat
├─ AGENTS.md
└─ .gitignore
```

> 内部资料（公司制度原文、真实业务数据、`.tools/` 构建链）按安全规范**不纳入本仓库**，由 `.gitignore` 排除。

---

## 8. 质量与测试 / Quality

- 后端单元测试 **307 个全绿**：`cd server && mvn -o test`。
- 集成测试 **34 个全绿**：Testcontainers PostgreSQL 16 验证 Flyway V1–V23、默认租户回填、13 张 `tenant_id NOT NULL` 表和数据库约束。
- 前端检查通过：`cd web && npm run build`（`vue-tsc --noEmit` + Vite production build）。
- 数据库结构由 Flyway 管理，当前迁移链 **V1–V23**；V23 多租户地基配套 `server/src/main/resources/db/rollback/V23__rollback.sql`。
- 架构约束有测试兜底：`ModuleBoundaryTest` 和 `TenantIsolationInventoryTest` 拦截跨层违规与实体隔离口径遗漏。
- 架构级决策留档于 `docs/decisions/`；踩过的坑写「根因 + 防再犯检查」，不只写结论。
- **零新增依赖**：能在既有依赖内解决就不引入新库。

---

## 9. 文档索引 / Docs

| 文档 | 内容 |
|---|---|
| [综合管理工作台产品需求文档.md](综合管理工作台产品需求文档.md) | 产品定位、用户角色、权限模型、四大模块功能需求、验收标准、MVP 范围 |
| [综合管理工作台技术方案与架构分层说明.md](综合管理工作台技术方案与架构分层说明.md) | 分层架构、技术栈、编码约束、模块依赖、AI 演进路线、ADR 决策记录 |
| [综合管理工作台业务调研与需求修订说明.md](综合管理工作台业务调研与需求修订说明.md) | 业务调研结论与需求修订说明 |
| [docs/安全加固说明.md](docs/安全加固说明.md)（公开脱敏版） | 安全加固清单（P0 已完成 / P1 待处理）与部署须知 |
| [docs/decisions/](docs/decisions/) | 架构决策记录（ADR）：AI 入口权限点、项目范围判定、知识库流式、上下文预算、流式决策 |
| [docs/侧边栏折痕-根因与防再犯检查.md](docs/侧边栏折痕-根因与防再犯检查.md) | 渲染层缺陷的取证方法与防再犯检查 |

---

## 10. 免责声明 / Disclaimer

- **本仓库为演示/作品集用途（portfolio demo）**，所有人员姓名、身份证号、手机号、工资数额、党费、慰问金等均为**合成假数据**，不含任何真实个人信息（《个人信息保护法》合规）。
- 公司名称（示范建工集团）、项目部名称（云岭/江湾/榕荫/南岸/荔园）均为**虚构示例**，与任何真实组织无关。
- 内部资料（公司制度原文、真实业务数据、内部构建工具链）已按安全规范排除在仓库之外。
- 写作台 AI 能力为「可插拔辅助」设计，**不直接自动生成未经审核的正式文件**；演示环境需自行在「AI 配置」中填入模型的 `base-url` 与 `api-key`（密钥以 `ENC(...)` 密文入库，口令来自 `WORKBENCH_AI_CRYPTO_KEY`），未配置时该能力自动降级为不可用。
- 生产部署请务必修改默认口令、启用 HTTPS、补齐 JWT 吊销与敏感字段管控（详见安全加固说明）。

---

## 11. License

[MIT](LICENSE) —— 可自由用于学习、演示与二次开发。

---

## 致谢 / Acknowledgements

感谢 [linux.do](https://linux.do/) 社区的佬友们：这里的讨论、踩坑记录和热心解答，是这个项目一路做下来最实在的助力。

