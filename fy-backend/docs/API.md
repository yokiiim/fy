# 副业培训平台 API 接口文档

> 版本：1.0.0
> 项目：`fy-backend`（Spring Boot 3.3.5 单体应用）
> 更新日期：2026-11-17

---

## 一、概述

### 1.1 服务信息

| 项 | 值 |
|----|----|
| BaseURL | `http://localhost:8080/api` |
| 数据格式 | JSON |
| 字符编码 | UTF-8 |
| 金额单位 | **分**（`price`、`totalAmount`、`realAmount` 等均为整数分，如 `9900` = 99 元） |
| 时间格式 | `yyyy-MM-dd HH:mm:ss`（如 `2026-12-01 23:59:59`） |

### 1.2 分页约定

分页接口统一使用 `pageNum`（页码，从 1 开始）+ `pageSize`（每页条数，默认 10）。

---

## 二、通用约定

### 2.1 统一响应结构

所有接口返回以下 JSON 结构：

```json
{
  "code": 200,
  "message": "success",
  "data": { }
}
```

| 字段 | 类型 | 说明 |
|------|------|------|
| code | Integer | 200 成功；500 业务异常；403 无权限 |
| message | String | 成功为 `success`，失败为错误原因 |
| data | Object | 业务数据，成功时返回；错误时为空 |

**成功示例**：

```json
{"code":200,"message":"success","data":{"id":1,"name":"Redis 实战入门"}}
```

**失败示例**：

```json
{"code":500,"message":"课程未上架"}
```

### 2.2 鉴权方式

本项目通过 HTTP Header 传递身份（简化实现，真实项目应使用 JWT）：

| Header | 说明 |
|--------|------|
| `X-User-Role` | 角色：0-超管 1-运营 2-学员 3-讲师 4-客户 |
| `X-User-Id` | 用户 ID |

**路径权限规则**（由 `AdminInterceptor` 控制）：

| 路径前缀 | 需要的角色 | 说明 |
|----------|-----------|------|
| `/api/admin/**` | 0（超管） | 超管拥有全部后台权限 |
| `/api/ops/**` | 1（运营） | 运营后台 |
| `/api/teacher/**` | 3（讲师） | 讲师端 |
| 其他路径 | 不拦截 | 无需 header，`userId` 走 query 参数 |

> 需要鉴权的接口在下方「鉴权」列标 ✅，并注明角色；标 ❌ 的无需 header。

---

## 三、公共数据字典

### 3.1 角色（role）

| 值 | 含义 |
|----|------|
| 0 | 超级管理员 |
| 1 | 运营 |
| 2 | 学员 |
| 3 | 讲师 / 服务者 |
| 4 | 客户 |

### 3.2 课程相关

| 字段 | 取值 |
|------|------|
| `status`（课程状态） | 1-待上架 2-已上架 3-下架 4-已完结 |
| `courseType`（课程类型） | 1-直播课 2-录播课 |
| `courseMode`（授课方式） | 1-线上 2-线下 |
| `isFree` | 0-付费 1-免费 |
| `auditStatus`（讲师审核） | 0-待审核 1-通过 2-拒绝 |

### 3.3 互动 / 消息

| 字段 | 取值 |
|------|------|
| `message.type` | 1-系统 2-评论回复 3-作业批改 4-私信 |
| `is_read` | 0-未读 1-已读 |
| `homework_submission.status` | 0-待批改 1-已批改 |
| `course_session.status` | 1-报名中 2-已满 3-已结束 |
| `exam_question.type` | 1-单选 2-多选 3-判断 4-填空 5-问答 |

### 3.4 营销 / 交易

| 字段 | 取值 |
|------|------|
| `coupon.type` | 1-满减 2-折扣（`amount=85` 表示 8.5 折） |
| `user_coupon.status` | 0-未使用 1-已使用 2-已过期 |
| `trade_order.status` | 1-待支付 2-已支付 3-已取消 |

---

## 四、错误码

| code | 说明 |
|------|------|
| 200 | 成功 |
| 403 | 无权限（缺 header 或角色不匹配） |
| 500 | 业务异常（`message` 里给具体原因） |

---

## 五、接口列表

### 5.1 用户模块（`/api/user`，不拦截）

| # | 方法 | 接口 | 鉴权 | 说明 |
|---|------|------|------|------|
| 1 | POST | `/api/user/sms` | ❌ | 发送验证码 |
| 2 | POST | `/api/user/register` | ❌ | 注册 |
| 3 | GET | `/api/user/{id}` | ❌ | 用户详情 |
| 4 | POST | `/api/user/login` | ❌ | 密码登录 |
| 5 | POST | `/api/user/password` | ❌ | 修改密码 |
| 6 | POST | `/api/user/apply-teacher` | ❌ | 申请成为讲师 |
| 7 | GET | `/api/user/apply-teacher/status` | ❌ | 查讲师申请状态 |

**1. 发送验证码**

```
POST /api/user/sms?phone=13800138000
```

参数：`phone`（String，必填，手机号）。验证码打印在控制台日志。

**2. 注册**

```
POST /api/user/register?phone=13800138000&code=123456&password=123456
```

参数：`phone`、`code`（验证码）、`password`。默认注册为学员（role=2）。

**3. 用户详情**

```
GET /api/user/1
```

返回 `data`：`User`（id、username、phone、nickname、avatar、role、status 等）。

**4. 密码登录**

```
POST /api/user/login?phone=13800138000&password=123456
```

返回 `data` 含 `role`，前端据此跳转不同页面。

**5. 修改密码**

```
POST /api/user/password?userId=1&phone=13800138000&code=123456&newPassword=654321
```

**6. 申请成为讲师**（body 为讲师信息）

```
POST /api/user/apply-teacher?userId=5
Content-Type: application/json
{"name":"王五","title":"Python 技术专家","intro":"5 年开发经验","specialties":"[\"Python\"]"}
```

**7. 查讲师申请状态**

```
GET /api/user/apply-teacher/status?userId=5
```

---

### 5.2 课程模块（`/api/course`，不拦截）

| # | 方法 | 接口 | 说明 |
|---|------|------|------|
| 8 | GET | `/api/course/{id}` | 课程详情（走缓存） |
| 9 | GET | `/api/course/{id}/detail` | 详情聚合 |
| 10 | GET | `/api/course/page` | 分页 / 搜索 |
| 11 | POST | `/api/course/{id}/study` | 上报学习行为（排行榜） |
| 12 | GET | `/api/course/hot` | 热门排行榜 |
| 13 | GET | `/api/course/{courseId}/reviews` | 顶级评论分页 |
| 14 | GET | `/api/course/reviews/{reviewId}/replies` | 回复列表 |
| 15 | POST | `/api/course/{courseId}/reviews` | 发表评论 |
| 16 | POST | `/api/course/reviews/{reviewId}/reply` | 回复评论 |
| 17 | POST | `/api/course/reviews/{reviewId}/vote` | 点赞 / 点踩 |
| 18 | POST | `/api/course/{courseId}/rating` | 课程评分 |
| 19 | GET | `/api/course/{courseId}/rating/summary` | 评分汇总 |
| 20 | GET | `/api/course/{courseId}/catalogue` | 课程目录树 |
| 21 | GET | `/api/course/video/{sectionId}` | 播放视频 |
| 22 | GET | `/api/course/{courseId}/sessions` | 线下场次列表 |
| 23 | POST | `/api/course/sessions/{id}/enroll` | 场次报名 |
| 24 | POST | `/api/course/{courseId}/favorite` | 收藏 / 取消 |
| 25 | GET | `/api/course/favorites` | 我的收藏 |
| 26 | POST | `/api/course/{courseId}/cart` | 加入购物车 |
| 27 | GET | `/api/course/cart` | 我的购物车 |
| 28 | DELETE | `/api/course/cart/{courseId}` | 移除购物车 |

**10. 分页 / 搜索**

```
GET /api/course/page?pageNum=1&pageSize=10&keyword=Redis&firstCateId=2&courseMode=1
```

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| pageNum | int | 否 | 页码，默认 1 |
| pageSize | int | 否 | 每页条数，默认 10 |
| keyword | String | 否 | 关键词（模糊匹配名称/简介） |
| firstCateId | Long | 否 | 一级分类 |
| secondCateId | Long | 否 | 二级分类 |
| thirdCateId | Long | 否 | 三级分类 |
| courseMode | int | 否 | 授课方式 1-线上 2-线下 |

**9. 详情聚合**（一次返回课程 + 讲师 + 目录 + 评分汇总 + 最新评价）

```
GET /api/course/1/detail
```

返回 `data`：

```json
{
  "course": { /* Course 对象 */ },
  "teacher": { /* CourseTeacher 对象 */ },
  "catalogue": [ /* 目录树 */ ],
  "rating": { "ratingCount": 3, "avgScore": 4.5, "distribution": {"5星": 2, "4星": 1} },
  "reviews": { /* 顶级评论分页 */ }
}
```

**15. 发表评论**

```
POST /api/course/1/reviews?userId=1
{"score":5,"content":"课程讲得很好"}
```

**16. 回复评论**（回复后自动给被回复人发消息）

```
POST /api/course/reviews/1/reply?userId=3
{"content":"感谢支持"}
```

**17. 点赞 / 点踩**（`type=1` 赞 `type=0` 踩；重复同类型=取消，不同类型=切换）

```
POST /api/course/reviews/1/vote?userId=1&type=1
```

**18. 课程评分**（每人每课一次，可改分）

```
POST /api/course/1/rating?userId=1
{"score":5}
```

**19. 评分汇总**（返回总分 + 1~5 星人数分布）

```
GET /api/course/1/rating/summary
```

**21. 播放视频**（按小节 ID，支持 Range 断点续播；免费小节直接播，付费小节校验是否已购）

```
GET /api/course/video/11?userId=1
```

**22 / 23. 线下场次**（`courseMode=2` 的课程）

```
GET /api/course/6/sessions                        # 场次列表
POST /api/course/sessions/1/enroll?userId=2       # 报名（满员/重复会报错）
```

**24~28. 收藏 / 购物车**

```
POST   /api/course/1/favorite?userId=1     # 收藏（返回 true=已收藏 false=已取消）
GET    /api/course/favorites?userId=1      # 我的收藏
POST   /api/course/1/cart?userId=1         # 加入购物车
GET    /api/course/cart?userId=1           # 我的购物车
DELETE /api/course/cart/1?userId=1         # 移除购物车
```

---

### 5.3 交易模块（`/api/trade`，不拦截）

| # | 方法 | 接口 | 说明 |
|---|------|------|------|
| 29 | POST | `/api/trade/order` | 下单（支持优惠券） |
| 30 | POST | `/api/trade/pay/{orderId}` | 模拟支付 |
| 31 | GET | `/api/trade/order/{orderId}` | 查订单 |
| 32 | GET | `/api/trade/orders` | 我的订单 |

**29. 下单**

```
POST /api/trade/order?userId=1&courseId=1&userCouponId=1
```

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| userId | Long | 是 | 学员 ID |
| courseId | Long | 是 | 课程 ID |
| userCouponId | Long | 否 | 用户优惠券 ID（不传=不抵扣） |

返回 `data`（`TradeOrder`）：`id`（订单号）、`totalAmount`（原价）、`discountAmount`（优惠）、`realAmount`（实付）。

**30. 模拟支付**（支付成功后自动生成课表 `learning_lesson`）

```
POST /api/trade/pay/123456789?channel=mock
```

---

### 5.4 学习模块（`/api/learning`，不拦截）

| # | 方法 | 接口 | 说明 |
|---|------|------|------|
| 33 | GET | `/api/learning/lessons` | 我的课表 |
| 34 | GET | `/api/learning/progress` | 学习进度 |
| 35 | POST | `/api/learning/record` | 上报学习进度 |
| 36 | GET | `/api/learning/homework` | 课程作业列表 |
| 37 | POST | `/api/learning/homework/{id}/submit` | 提交作业 |
| 38 | POST | `/api/learning/certificate` | 发证 |
| 39 | GET | `/api/learning/certificates` | 我的证书 |
| 40 | GET | `/api/learning/certificate/{id}` | 证书详情 |
| 41 | POST | `/api/learning/note` | 添加笔记 |
| 42 | GET | `/api/learning/notes` | 我的笔记 |
| 43 | DELETE | `/api/learning/note/{id}` | 删除笔记 |

**35. 上报学习进度**

```
POST /api/learning/record?userId=1&courseId=1&sectionId=11&moment=300&finished=true
```

**37. 提交作业**

```
POST /api/learning/homework/1/submit?userId=1
{"content":"这是我的作业内容"}
```

**38. 发证**（需先有及格考试记录 `exam_record.passed=1`）

```
POST /api/learning/certificate?userId=1&courseId=1
```

**41. 添加笔记**

```
POST /api/learning/note?userId=1
{"courseId":1,"sectionId":11,"content":"Redis 是内存数据库"}
```

---

### 5.5 考试模块（`/api/exam`，不拦截）

| # | 方法 | 接口 | 说明 |
|---|------|------|------|
| 44 | GET | `/api/exam/questions` | 随机抽题 |
| 45 | POST | `/api/exam/submit` | 提交考试 |
| 46 | GET | `/api/exam/records` | 考试历史 |
| 47 | GET | `/api/exam/records/latest` | 最近一次考试 |
| 48 | GET | `/api/exam/record/{id}` | 考试详情 |

**44. 随机抽题**

```
GET /api/exam/questions?courseId=1&count=5
```

**45. 提交考试**（body 为「题目 id : 答案」映射）

```
POST /api/exam/submit?courseId=1&userId=1
{"1":"B","2":"D","3":"F","4":"B","5":"T"}
```

---

### 5.6 讲师端（`/api/teacher`，需 `X-User-Role: 3`）

| # | 方法 | 接口 | 说明 |
|---|------|------|------|
| 49 | GET | `/api/teacher/courses` | 我的课程 |
| 50 | GET | `/api/teacher/students` | 我的学员 |
| 51 | GET | `/api/teacher/students/progress` | 学员学习进度 |
| 52 | GET | `/api/teacher/exam/analysis` | 考试成绩分析 |
| 53 | POST | `/api/teacher/homework` | 布置作业 |
| 54 | GET | `/api/teacher/homework/{id}/submissions` | 作业提交列表 |
| 55 | POST | `/api/teacher/homework/submissions/{id}/review` | 批改作业 |
| 56 | POST | `/api/teacher/sessions` | 创建线下场次 |
| 57 | GET | `/api/teacher/sessions/{id}/enrolls` | 场次报名名单 |

**所有讲师端接口需带 header**：

```
X-User-Role: 3
X-User-Id: 1        # 讲师 user_id（张三）
```

**53. 布置作业**

```
POST /api/teacher/homework
{"courseId":1,"title":"第一章作业","content":"完成课后练习","deadline":"2026-12-01 23:59:59"}
```

**55. 批改作业**（批改后自动给学员发消息）

```
POST /api/teacher/homework/submissions/1/review?score=90&comment=完成得很好
```

**56. 创建线下场次**（只能给自己的线下课程）

```
POST /api/teacher/sessions
{"courseId":6,"title":"第2期","address":"杭州市滨江区...","startTime":"2026-12-09T18:30:00","capacity":15}
```

---

### 5.7 运营后台（`/api/ops`，需 `X-User-Role: 1`）

| # | 方法 | 接口 | 说明 |
|---|------|------|------|
| 58 | GET | `/api/ops/courses` | 课程列表 |
| 59 | POST | `/api/ops/courses/{id}/status` | 课程上下架 |
| 60 | GET | `/api/ops/users` | 用户列表 |
| 61 | POST | `/api/ops/users/{id}/status` | 禁用 / 启用用户 |
| 62 | GET | `/api/ops/teacher-applies` | 讲师申请列表 |
| 63 | POST | `/api/ops/teacher-applies/{id}/approve` | 通过讲师申请 |
| 64 | POST | `/api/ops/teacher-applies/{id}/reject` | 拒绝讲师申请 |
| 65 | POST | `/api/ops/coupons` | 创建优惠券 |

**所有运营接口需带 header**：

```
X-User-Role: 1
X-User-Id: 2        # 运营 user_id
```

**59. 课程上下架**

```
POST /api/ops/courses/1/status?status=2    # 1待上架 2已上架 3下架 4已完结
```

**65. 创建优惠券**

```
POST /api/ops/coupons
{"name":"满100减20","type":1,"threshold":10000,"amount":2000,"totalCount":100,"validStart":"2026-11-01T00:00:00","validEnd":"2026-12-31T23:59:59"}
```

---

### 5.8 超级管理端（`/api/admin`，需 `X-User-Role: 0`）

| # | 方法 | 接口 | 说明 |
|---|------|------|------|
| 66 | POST | `/api/admin/login` | 管理员登录 |
| 67 | GET | `/api/admin/users` | 用户列表 |
| 68 | GET | `/api/admin/courses` | 课程列表（全状态） |
| 69 | POST | `/api/admin/users/{id}/role` | 任命运营 |

**所有超管接口需带 header**：

```
X-User-Role: 0
X-User-Id: 1
```

**69. 任命运营**（把 user 2 设为 role=1）

```
POST /api/admin/users/2/role?role=1
```

---

### 5.9 消息模块（`/api/message`，不拦截）

| # | 方法 | 接口 | 说明 |
|---|------|------|------|
| 70 | GET | `/api/message/list` | 消息列表 |
| 71 | GET | `/api/message/unread-count` | 未读消息数 |
| 72 | POST | `/api/message/read/{id}` | 标记已读 |
| 73 | POST | `/api/message/send` | 手动发送消息 |

**73. 手动发送消息**

```
POST /api/message/send
{"fromUserId":1,"toUserId":2,"type":4,"title":"私信","content":"你好"}
```

> 说明：评论被回复、作业被批改时，系统会自动发送消息（type=2 / type=3），无需手动调用。

---

### 5.10 营销模块（`/api/promotion`，不拦截）

| # | 方法 | 接口 | 说明 |
|---|------|------|------|
| 74 | GET | `/api/promotion/coupons` | 可领取优惠券列表 |
| 75 | POST | `/api/promotion/coupons/{couponId}/receive` | 领取优惠券 |
| 76 | GET | `/api/promotion/coupons/my` | 我的优惠券 |

**75. 领取优惠券**

```
POST /api/promotion/coupons/1/receive?userId=1
```

**76. 我的优惠券**（返回 `userCouponId` 用于下单抵扣）

```
GET /api/promotion/coupons/my?userId=1
```

---

## 六、完整测试用例

所有接口的**可直接运行的 HTTP 请求**（含 header、body 示例）见项目根目录的 `api-test.http` 文件，可用 IDEA 的 REST Client 插件直接执行。
