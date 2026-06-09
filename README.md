# OKJ 项目工作进度跟踪系统

基于 **Java 21 + Spring Boot 3** 的员工项目工作进度跟踪系统，支持从腾讯文档智能表格同步项目数据、管理员配置资料类型、用户互相派发任务、首页展示未完成/今日完成工作、✅ 标记完成，以及即将逾期的右上角弹窗提醒。

## 功能概览

| 模块 | 说明 |
|------|------|
| 腾讯文档同步 | 从智能表格读取「项目详情」「工作计划」子表，支持 MCP Token 或 OpenAPI 两种方式 |
| 资料类型管理 | 管理员可新增/停用资料类型（对应图一「资料类型」列） |
| 任务派发 | 用户选择项目、资料类型、编制人、计划完成日期进行派发 |
| 员工首页 | 未完成工作列表 + 今日完成列表 |
| 完成标记 | 点击 ✅ 写入实际完成日期，自动计算时效偏差（逾期/按期/提前） |
| 逾期提醒 | 计划完成日前 N 天（默认 3 天）及已逾期任务，右上角 Toast 弹窗 |

## 环境要求

- JDK 21
- Maven 3.9+

## 快速启动

```bash
cd d:\desktop\OKJ
mvn spring-boot:run
```

浏览器访问：http://localhost:8080

### 默认管理员

| 用户名 | 密码 | 角色 |
|--------|------|------|
| admin | admin123 | 管理员 |

首次启动会自动创建上述管理员账号。请登录后立即修改密码，并在管理后台配置腾讯文档 Token、排水云链接等。

## 腾讯文档配置

### 方式一：MCP Token（推荐，对应图三）

1. 打开 https://docs.qq.com/open/auth/mcp.html 获取 Token
2. 在腾讯文档 URL 中获取 `fileID`，通过 `smartsheet.list_tables` 获取各子表 `sheet_id`
3. 设置环境变量或修改 `application.yml`：

```yaml
tencent-docs:
  token: 你的MCP_Token
  file-id: 300000000$XXXXXXXX
  work-plan-sheet-id: 工作计划子表ID    # 对应图一
  project-sheet-id: 电气/项目子表ID      # 对应图二
```

### 方式二：OpenAPI OAuth

```yaml
tencent-docs:
  access-token: ACCESS_TOKEN
  client-id: CLIENT_ID
  open-id: OPEN_ID
  file-id: ...
  work-plan-sheet-id: ...
  project-sheet-id: ...
```

配置完成后，管理员在 `/admin` 页面点击「立即同步」，或等待定时任务（默认每 30 分钟）自动同步。

## 字段映射

### 工作计划子表（图一）

| 表格列 | 系统字段 |
|--------|----------|
| 任务分配人 | assigner |
| 编制人 | assignee |
| 项目名称 | project |
| 资料类型 | materialType |
| 分配日期 | assignedDate |
| 计划完成日期 | plannedCompletionDate |
| 实际完成日期 | actualCompletionDate |
| 时效偏差 / 偏差天数 | 自动计算 |
| 当前进度停滞原因 | stagnationReason |

### 项目详情子表（图二）

| 表格列 | 系统字段 |
|--------|----------|
| 项目名称 | name |
| 区域 | region |
| 负责人 | managerName |
| 备注 | remark |

## API 摘要

| 方法 | 路径 | 说明 |
|------|------|------|
| POST | /api/auth/login | 登录 |
| GET | /api/dashboard/pending | 未完成工作 |
| GET | /api/dashboard/completed-today | 今日完成 |
| POST | /api/tasks/assign | 派发任务 |
| POST | /api/tasks/{id}/complete | 标记完成 |
| GET | /api/notifications | 未读提醒 |
| POST | /api/material-types | 新增资料类型（管理员） |
| POST | /api/sync/tencent-docs | 手动同步（管理员） |

## 项目结构

```
src/main/java/com/okj/tracker/
├── client/          # 腾讯文档 HTTP 客户端
├── config/          # 配置与初始化
├── controller/      # REST + 页面路由
├── dto/             # 数据传输对象
├── model/           # 实体与枚举
├── repository/      # JPA 仓库
├── service/         # 业务逻辑
└── web/             # 会话与异常处理
```

## 后续可扩展

- 接入 Spring Security + JWT
- 按部门（电气/水泵/机械/采购）分 Tab 展示
- WebSocket 实时推送逾期提醒
- 双向同步冲突处理与审计日志
