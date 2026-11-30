# 副业培训平台

面向「学技能、做副业」场景的在线培训平台，覆盖课程、学习、考试、证书、交易、讲师、运营、客服与 AI 学习助手。

| 目录 | 说明 |
|---|---|
| [fy-backend](fy-backend/README.md) | Spring Boot 3.3.5 单体后端：MyBatis-Plus、Redis、JWT、SSE、Spring AI |
| [fy-web](fy-web) | Vue 3 + Vite + Element Plus + Pinia 前端 |

## 快速开始

```powershell
# 1. 构建前端
cd fy-web
npm install
npm run build

# 2. 启动全部服务
cd ../fy-backend
$env:DASHSCOPE_API_KEY="你的百炼 Key"
$env:FY_JWT_SECRET="请替换为至少32位的随机字符串"
docker compose up -d --build
```

访问 <http://localhost>。中间件端口：MySQL `3307`、Redis `6380`、RabbitMQ 管理台 `15673`。

## 环境变量

仓库不含任何真实密钥，运行时通过环境变量注入，模板见 [fy-backend/.env.example](fy-backend/.env.example)（复制为 `fy-backend/.env` 后 docker compose 会自动读取）：

| 变量 | 必填 | 说明 |
|---|---|---|
| `DASHSCOPE_API_KEY` | AI 功能必填 | 阿里云百炼 Key，对话与向量化共用 |
| `FY_JWT_SECRET` | 必填 | JWT 签名密钥，至少 32 位 |
| `OPENAI_API_KEY` | 否 | OpenAI 兼容模型 Key，不启用时给占位值 |
| `DB_USERNAME` / `DB_PASSWORD` | 否 | 本机直连数据库账号，默认 `root` / `root` |

## 演示账号

由 `init.sql` 初始化，仅用于本地体验，部署后请立即改密：

| 角色 | 手机号 | 密码 |
|---|---|---|
| 超级管理员 | 13900000000 | 123456 |
| 学员 | 13911119999 | 123456 |
| 讲师 | 13800138000 | 123456 |

## 文档

- [需求与功能清单](fy-backend/docs/需求说明.md)
- [接口文档](fy-backend/docs/API.md)
- [数据库设计](fy-backend/database/数据库设计.md)
- [部署说明](fy-backend/docs/部署说明.md)
- [测试报告](fy-backend/docs/测试报告.md)
