# 副业培训平台 - 前端

Vue 3 + Vite + Element Plus + Pinia 构建的学员端、讲师端、运营端、客服端与超管端页面。

## 技术栈

| 组件 | 版本 |
|---|---|
| Vue | 3.5 |
| Vite | 8 |
| Element Plus | 2.14 |
| Pinia | 4 |
| Vue Router | 5 |
| Axios | 1.21 |

## 启动

```powershell
npm install
npm run dev      # 开发模式，默认 http://localhost:5173
npm run build    # 构建产物输出到 dist
```

开发环境由 `vite.config.js` 代理转发：`/api` 与 `/chat` 均指向后端 `http://localhost:8080`，本地开发不需要额外配置跨域。

生产环境由 Nginx 托管 `dist` 并反向代理接口，配置见后端仓库的 `docs/部署说明.md`。SPA 使用 history 路由，Nginx 必须配置 `try_files $uri $uri/ /index.html`，否则刷新子页面会 404。

## 目录结构

```text
src/
├── api/        # 按模块封装的接口（course、trade、learning、exam、ticket、chat 等）
├── assets/     # 静态资源
├── components/ # 公共组件
├── layout/     # 公共布局与后台布局
├── router/     # 路由与权限守卫
├── stores/     # Pinia 状态（登录用户与角色）
├── utils/      # axios 封装、SSE 订阅
├── views/      # 页面，按角色与业务划分
└── main.js     # 应用入口
```

## 约定

- **请求**：`utils/request.js` 统一注入 `Authorization: Bearer <token>`，并在响应拦截器里按响应体 `code` 判断业务成败；
- **流式**：AI 对话与工单推送使用 `fetch + ReadableStream`（`EventSource` 无法携带 Authorization），封装在 `utils/sse.js`；
- **登录态**：`stores/user.js` 管理用户与角色，持久化在 `localStorage`；路由守卫与请求层直接读持久化数据做鉴权；
- **权限**：路由 `meta.roles` 标记可访问角色，越权访问跳 403 页面。

## 页面

| 角色 | 页面 |
|---|---|
| 学员 | 首页、课程列表与详情、购物车、订单、收藏、学习中心、考试、证书、作业、笔记、消息、工单、AI 助手 |
| 讲师 | 课程工作台、学员进度、作业批改 |
| 运营 | 用户、课程、讲师入驻审核、优惠券、平台规则库 |
| 客服 | 客服工作台（工单认领、回复、转派、实时推送） |
| 超管 | 数据看板、用户、课程、订单管理 |
