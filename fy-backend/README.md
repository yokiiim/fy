# 副业培训平台

面向“学技能、做副业”场景的在线培训平台，采用 Spring Boot 单体后端 + Vue 3 前端，覆盖课程、学习、考试、证书、交易、讲师、运营、客服与 AI 学习助手。

## 技术栈

| 组件 | 技术 | 版本 |
|---|---|---|
| 语言 | Java | 17 |
| 后端框架 | Spring Boot | 3.3.5 |
| AI 框架 | Spring AI / Spring AI Alibaba | 1.0.0 / 1.0.0.2 |
| ORM | MyBatis-Plus | 3.5.9 |
| 数据库 | MySQL | 8.0 |
| 缓存 | Redis | 7 |
| 前端 | Vue 3 + Vite + Element Plus + Pinia | - |
| 鉴权 | JWT | - |
| 流式输出 | SSE（WebFlux Flux） | - |
| 反向代理 | Nginx | 1.27+ |
| 部署 | Docker Compose | - |
| 测试 | JUnit 5 + Testcontainers | - |

> `docker-compose.yml` 中保留了 RabbitMQ 与 Elasticsearch 服务，但当前业务代码未依赖。

## 功能概览

- 学员端：课程浏览、收藏购物车、领券下单、学习课表、断点续播、笔记、考试、证书、订单、售后工单；
- 讲师端：课程工作台、学员与进度、考试分析、作业批改、线下场次报名；
- 运营 / 超管：用户与课程管理、讲师入驻审核、优惠券、平台规则库、消息触达报表、订单退款；
- 客服端：工单建单、认领、回复、转派、解决、关闭、满意度与实时推送；
- AI 助手：意图识别与智能体分发、课程 RAG 问答与引用、写操作确认、学习计划、Token 预算与调用链路落库。

## 文档索引

| 文档 | 说明 |
|---|---|
| [需求与功能清单](docs/需求说明.md) | 角色、功能范围、业务流程、验收标准 |
| [接口文档](docs/API.md) | 统一响应、鉴权、分页、错误码与接口明细 |
| [Swagger 使用说明](docs/swagger-api-guide.md) | OpenAPI 文档访问与调试 |
| [数据库设计](database/数据库设计.md) | 模块划分、ER 关系、表结构 |
| [部署说明](docs/部署说明.md) | 本机与 Docker 部署、Nginx 配置、常见问题 |
| [测试报告](docs/测试报告.md) | 单元测试、评测、集成测试与缺陷记录 |

## 环境变量与演示账号

| 变量 | 必填 | 说明 |
|---|---|---|
| `DASHSCOPE_API_KEY` | AI 功能必填 | 阿里云百炼 Key，对话与向量化共用 |
| `OPENAI_API_KEY` | 否 | OpenAI 兼容模型 Key，不启用时给占位值 |
| `FY_JWT_SECRET` | 必填 | JWT 签名密钥，无默认值，至少 32 个字符 |
| `DB_USERNAME` / `DB_PASSWORD` | 否 | 本机直连数据库的账号密码，默认 `root` / `root` |
| `MYSQL_ROOT_PASSWORD` | 否 | Compose 中 MySQL 的 root 密码，默认 `root` |

仓库不含任何真实密钥，本地运行时自行通过环境变量注入（参考 [.env.example](.env.example)）。

演示账号（由 `init.sql` 初始化，仅用于本地体验，部署后请立即改密）：

| 角色 | 手机号 | 密码 |
|---|---|---|
| 超级管理员 | 13900000000 | 123456 |
| 学员 | 13911119999 | 123456 |
| 讲师 | 13800138000 | 123456 |

## 快速启动

### 方式一：Docker Compose（推荐）

```powershell
# 1. 构建前端（Nginx 托管的是 dist，不是源码）
cd fy-web
npm install
npm run build

# 2. 启动全部服务
cd fy-backend
$env:DASHSCOPE_API_KEY="你的百炼 Key"
$env:FY_JWT_SECRET="请替换为至少32位的随机字符串"
docker compose up -d --build
```

访问：

- 平台：<http://localhost>
- 后端：<http://localhost:8080>
- MySQL：`localhost:3307`（默认 root/root，库 `fy_db`，可用 `MYSQL_ROOT_PASSWORD` 覆盖）
- Redis：`localhost:6380`

首次启动会在空数据卷上按顺序执行 `init.sql`、`ai_tables.sql`、`learning_plan.sql`、`message_reach.sql`、`service_module.sql`、`course_content_seed.sql`。已有数据不要重跑 `init.sql`（含 `DROP TABLE`）。

### 方式二：本机开发

```powershell
# 1. 只启动 MySQL / Redis
cd fy-backend
docker compose up -d mysql redis

# 2. 按顺序初始化数据库（连接 localhost:3307）
#    init.sql → ai_tables.sql → learning_plan.sql
#    → message_reach.sql → service_module.sql → course_content_seed.sql

# 3. 启动后端
$env:DASHSCOPE_API_KEY="你的百炼 Key"
$env:FY_JWT_SECRET="请替换为至少32位的随机字符串"
$env:SPRING_DATASOURCE_URL="jdbc:mysql://localhost:3307/fy_db?useUnicode=true&characterEncoding=utf8&useSSL=false&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true"
$env:SPRING_DATASOURCE_USERNAME="root"
$env:SPRING_DATASOURCE_PASSWORD="root"
mvn spring-boot:run

# 4. 启动前端
cd ..\fy-web
npm install
npm run dev
```

生产模式可用 Nginx 托管构建产物，配置见 [部署说明](docs/部署说明.md)。

## 目录结构

```text
fy-backend/
├── src/main/java/com/fy/
│   ├── ai/          # 智能体、RAG、工具治理、预算、trace
│   ├── admin/       # 超管端
│   ├── ops/         # 运营端、规则库、触达报表
│   ├── course/      # 分类、目录、视频、评价、收藏购物车、场次
│   ├── learning/    # 课表、进度、笔记、证书、学习计划
│   ├── exam/        # 抽题与判分
│   ├── homework/    # 作业提交与批改
│   ├── trade/       # 下单、模拟支付、超时关单
│   ├── promotion/   # 优惠券
│   ├── teacher/     # 讲师中心
│   ├── support/     # 客服工单与平台规则
│   ├── message/     # 站内消息与提醒触达
│   ├── user/        # 注册登录、讲师申请
│   └── common/ config/   # 统一响应、异常、JWT、拦截器
├── database/        # AI、客服、学习计划、语料脚本与数据库设计
├── docs/            # 需求、接口、部署、测试文档
├── docker-compose.yml
├── Dockerfile
├── nginx.conf            # 容器 Nginx
└── nginx.local.conf      # Windows 本机 Nginx
```

前端 `fy-web/` 按 `views/` 划分学员、讲师、运营、客服、超管页面，`api/` 统一封装接口，`utils/sse.js` 处理流式订阅。

## 关键设计

- **权限**：JWT + 拦截器解析身份，接口校验角色，前端路由按 `meta.roles` 控制访问；
- **SSE**：AI 对话与工单推送均走流式；前端使用 `fetch + ReadableStream`（`EventSource` 无法携带 Authorization）；
- **工具治理**：固定顺序“角色校验 → 二次确认 → 幂等 → 超时 → 审计 → 结果裁剪”；
- **RAG**：课程简介/目录/正文切块入库，检索结果带课程与小节引用，拒答分代码判定与生成后校验两层；
- **成本**：多模型候选链 + 单用户日预算，超限直接返回固定话术；
- **可观测**：会话、消息、trace、工具调用四表落库，流式异常与取消也会记录状态。

## 测试

```powershell
cd fy-backend
mvn test
```

评测与集成测试需要额外环境：

```powershell
mvn test -Dtest=RagEvalIT -Deval.enabled=true
mvn test -Dtest=OrderFlowIT
mvn test -Dtest=SmokeIT -Dsmoke.baseUrl=http://localhost:8080
```

详细结果见 [测试报告](docs/测试报告.md)。

## 已知限制

- 支付为模拟实现，未接入真实支付渠道；
- RabbitMQ、Elasticsearch 未接入业务链路；
- 未做多实例下的分布式锁与统一限流；
- 视频文件存本地 `./videos`，生产环境应替换为对象存储；
- 未做端到端答案质量自动评测，当前以检索评测与人工抽查为主。
