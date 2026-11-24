# Meridian Framework 设计

- 日期：2026-11-22
- 状态：已确认
- 阶段：一期 MVP 设计
- 定位：先服务自己团队的真实项目，逐步演进为企业开发底座

## 1. 项目定位

本项目是一套企业级全栈开发模板与工程底座。一期目标是提供可复制、可启动、可测试、可部署的完整基础工程，而不是一次性构建大型平台或通用框架 SDK。

一期完成后，团队应能用它启动一个真实企业项目的基础版本，并获得：

- 登录认证与 JWT 令牌管理
- 用户、组织、角色、菜单、配置和日志管理
- 后端接口权限校验
- 前端动态菜单与权限路由
- 统一工程规范、测试基线和本地开发环境
- 专业工作台风格的现代前端设计系统基础

### 1.1 一期不做的能力

以下能力明确不进入一期，避免范围失控：

- 微服务拆分
- 多租户
- 工作流引擎
- 文件服务
- 消息中心
- 代码生成器
- AI 工作台
- 复杂数据权限
- 插件市场
- 框架 SDK 与 CLI
- 配置中心、注册中心、网关等平台化设施

这些能力可以在现有模块边界上演进，但不影响一期交付。

## 2. 命名与包名规范

项目统一使用 Meridian 命名体系：

| 类型 | 命名 |
|---|---|
| 产品名 | Meridian Framework |
| 中文名 | Meridian 企业级开发框架 |
| 仓库 / 目录名 | `meridian-framework` |
| 数据库名 | `meridian_framework` |
| Maven groupId | `com.meridian` |
| Java 基础包 | `com.meridian` |
| 后端启动模块 | `meridian-server` |
| 前端应用名 | `meridian-web` |

Maven 模块命名：

```text
meridian-platform-core
meridian-platform-web
meridian-platform-security
meridian-platform-data
meridian-platform-logging
meridian-module-system
meridian-module-auth
meridian-server
```

Java 包结构：

```text
com.meridian
├── platform
│   ├── core
│   ├── web
│   ├── security
│   ├── data
│   └── logging
├── modules
│   ├── system
│   └── auth
└── server
```

命名规则：

1. Maven `groupId` 统一使用 `com.meridian`。
2. Java 基础包统一从 `com.meridian` 开始。
3. 平台模块代码位于 `com.meridian.platform.*`。
4. 业务模块代码位于 `com.meridian.modules.*`。
5. 启动代码位于 `com.meridian.server`。
6. 前端应用名使用 `meridian-web`，不把 Java 包名混入前端目录命名。
7. 新模块必须先定义 Maven artifactId、Java 包名、API 前缀和数据表前缀，再开始实现。

## 3. 总体技术决策

| 领域 | 决策 |
|---|---|
| 工程组织 | Monorepo 模板工程 |
| 后端语言 | Java 17+ |
| 后端框架 | Spring Boot 4.1.3 |
| API 文档 | SpringDoc OpenAPI 3.1.1 |
| 后端构建 | Maven 多模块 |
| 数据库 | MySQL 8 |
| ORM | MyBatis-Plus 3.5.17 / Boot 4 starter |
| 数据迁移 | Flyway |
| 连接池 | HikariCP |
| 安全 | Spring Security + JWT + RBAC |
| 应用架构 | 单体模块化 |
| 前端框架 | Vue 3 + TypeScript + Vite |
| 状态管理 | Pinia |
| 样式 | Tailwind CSS |
| 组件基础 | shadcn-vue / Reka UI |
| 前端风格 | 专业工作台设计语言 |
| 前端包管理 | pnpm |
| 本地依赖 | Docker Compose |
| 测试 | JUnit、Mockito、Spring Boot Test、Testcontainers、Vitest、Playwright |

## 4. 总体架构

### 4.1 工程结构

```text
meridian-framework/
├── backend/
│   ├── platform/
│   │   ├── meridian-platform-core/  # 统一响应、异常、常量、工具、基础类
│   │   ├── meridian-platform-web/   # Web 配置、参数校验、OpenAPI、全局异常
│   │   ├── meridian-platform-security/ Spring Security、JWT、登录上下文、权限注解
│   │   ├── meridian-platform-data/   # MyBatis-Plus、数据源、分页、审计字段填充
│   │   └── meridian-platform-logging/ TraceId、请求日志、操作日志
│   ├── modules/
│   │   ├── meridian-module-system/   # 用户、组织、角色、菜单、配置、日志
│   │   └── meridian-module-auth/     # 登录、刷新令牌、退出、登录日志
│   └── meridian-server/            # Spring Boot 启动模块
│
├── frontend/
│   ├── src/
│   │   ├── app/                    # 入口、路由、Provider
│   │   ├── layouts/                # AppShell、认证布局、空白布局
│   │   ├── components/
│   │   │   ├── ui/                 # shadcn-vue 基础组件
│   │   │   └── business/           # 企业通用组件
│   │   ├── modules/
│   │   │   ├── auth/
│   │   │   ├── dashboard/
│   │   │   └── system/
│   │   ├── api/                    # axios、拦截器、接口封装、类型
│   │   ├── stores/                 # Pinia
│   │   ├── styles/                 # Tailwind 与 design tokens
│   │   └── lib/                    # 工具、权限判断、格式化
│   └── package.json
│
├── docs/
│   ├── architecture.md
│   ├── backend-guidelines.md
│   ├── frontend-design-system.md
│   └── development.md
│
├── docker/mysql/init/
├── docker-compose.yml
└── README.md
```

### 4.2 后端架构原则

后端采用单体模块化：

```text
meridian-server
   └── 组装 modules
         └── modules 使用 platform 能力
```

约束：

1. `platform` 只提供技术能力，不包含业务逻辑、业务表或对业务模块的依赖。
2. `modules` 提供业务能力。`system` 管系统数据，`auth` 管认证流程。
3. 模块之间不能跨模块直接访问对方 Mapper；需要数据时通过明确的 Service API。
4. `meridian-server` 保持薄启动层，只负责配置、扫描和组装。
5. 数据库结构由 Flyway 管理，禁止手工改库后不补迁移脚本。
6. API 契约、错误结构和权限语义必须稳定，避免模板被复制后立刻产生分叉。

### 4.3 前端架构原则

前端采用专业工作台底座，而不是传统旧式后台模板：

```text
AppShell
├── 顶部栏：品牌、全局搜索入口、通知、帮助、用户菜单
├── 左侧导航：权限菜单、分组、折叠
├── 内容区：页面、面包屑、操作区
└── 反馈层：Toast、Dialog、Drawer、全局错误状态
```

分层：

1. `styles` 定义 design tokens 与主题变量。
2. `components/ui` 保存 shadcn-vue 生成并可修改的基础组件。
3. `components/business` 封装企业系统通用模式。
4. `modules` 按业务域组织页面。
5. `api` 统一请求、错误处理和类型。
6. `stores` 只保存跨页面状态，页面内状态优先局部管理。

## 5. 后端 MVP 设计

### 5.1 platform 模块职责

#### meridian-platform-core

- `Result<T>` 统一响应
- `PageResult<T>` 分页响应
- `BusinessException`
- `ErrorCode`
- 当前用户上下文
- 通用工具、常量、基础异常转换

该模块尽量不依赖 Web、Security、MyBatis 等具体技术。

#### meridian-platform-web

- 全局异常处理
- Jakarta Validation 配置
- Jackson 统一序列化
- CORS 配置
- SpringDoc OpenAPI 配置
- API 文档分组

#### meridian-platform-security

- Spring Security 配置
- JWT 生成、解析、校验
- 认证过滤器
- `BCryptPasswordEncoder`
- 当前登录用户上下文
- `@RequirePermission` 权限注解
- 用户权限加载接口抽象

该模块提供机制，不包含用户表和登录业务。

#### meridian-platform-data

- MyBatis-Plus 配置
- 分页插件
- 雪花 ID 配置
- 审计字段自动填充
- Mapper 基类与数据访问规范

#### meridian-platform-logging

- TraceId
- 请求日志
- 操作日志注解与切面
- 敏感参数脱敏
- 登录日志与操作日志基础设施

一期只写数据库日志，不引入 ELK、SkyWalking 或 OpenTelemetry。

### 5.2 auth 模块

接口：

```text
POST /api/auth/login       登录
POST /api/auth/refresh     刷新令牌
POST /api/auth/logout      退出登录
GET  /api/me/profile       当前用户资料
GET  /api/me/menus         当前用户菜单树
GET  /api/me/permissions   当前用户权限编码
```

登录流程：

```text
提交用户名与密码
    ↓
查询用户
    ↓
检查用户状态
    ↓
BCrypt 校验密码
    ↓
查询角色与权限
    ↓
生成 Access Token 与 Refresh Token
    ↓
保存 Refresh Token 哈希
    ↓
记录登录日志
    ↓
返回令牌与基础用户信息
```

安全规则：

- 用户不存在与密码错误统一提示“用户名或密码错误”。
- 禁用账号不能登录。
- 密码使用 BCrypt 哈希。
- Access Token 不查库，用于高频接口访问。
- Refresh Token 查库校验，用于旋转和登出。
- Refresh Token 只保存哈希，不保存明文。
- 一期允许多端在线，不做单设备限制。
- Refresh Token 使用 `HttpOnly` + `Secure` + `SameSite=Strict`、`Path=/api/auth` 的 Cookie。
- Refresh 与登出必须携带显式确认头 `X-Meridian-Refresh: 1` 作为 Cookie CSRF 防护。
- Access Token 与 Refresh Token 每次成功刷新都轮换，旧 Token 立即废弃。
- 初始管理员仅在 `dev` 且 `sys_user` 无活跃用户时创建，密码必须来自环境变量且至少 8 位。

### 5.3 system 模块

#### 用户管理

```text
GET    /api/system/users
GET    /api/system/users/{id}
POST   /api/system/users
PUT    /api/system/users/{id}
DELETE /api/system/users/{id}
PATCH  /api/system/users/{id}/status
PATCH  /api/system/users/{id}/password
```

能力：分页、筛选、创建、编辑、启用、禁用、重置密码、分配角色、查看详情。

#### 组织管理

```text
GET    /api/system/orgs
POST   /api/system/orgs
PUT    /api/system/orgs/{id}
DELETE /api/system/orgs/{id}
```

组织是树形结构。存在子组织或用户时禁止删除，只能禁用。

#### 角色管理

```text
GET    /api/system/roles
POST   /api/system/roles
PUT    /api/system/roles/{id}
DELETE /api/system/roles/{id}
GET    /api/system/roles/{id}/menus
PUT    /api/system/roles/{id}/menus
```

#### 菜单管理

```text
GET    /api/system/menus
POST   /api/system/menus
PUT    /api/system/menus/{id}
DELETE /api/system/menus/{id}
```

菜单类型：目录、菜单、按钮 / 操作权限。后端只返回 `component_key`，前端负责映射本地组件，后端不能注入 Vue 代码。

#### 系统配置

```text
GET /api/system/configs
PUT /api/system/configs
```

一期仅支持简单 key-value 配置。令牌有效期等安全关键项以配置文件和环境变量为准，数据库配置只承载站点名称、默认首页等非安全项。

#### 当前用户

```text
GET /api/me/profile
GET /api/me/menus
GET /api/me/permissions
```

### 5.4 统一响应

成功：

```json
{
  "code": 0,
  "message": "success",
  "data": {},
  "traceId": "trace-id"
}
```

分页：

```json
{
  "code": 0,
  "message": "success",
  "data": {
    "records": [],
    "total": 100,
    "page": 1,
    "size": 20
  },
  "traceId": "trace-id"
}
```

错误：

```json
{
  "code": "AUTH_1001",
  "message": "用户名或密码错误",
  "data": null,
  "traceId": "trace-id"
}
```

错误码采用稳定字符串前缀：

```text
COMMON_0001    系统内部错误
AUTH_1001      用户名或密码错误
AUTH_1002      登录已过期
AUTH_1003      无权限访问
SYSTEM_2001    用户不存在
SYSTEM_2002    角色已存在
```

## 6. 前端 MVP 设计

### 6.1 专业工作台设计语言

目标不是视觉炫技，而是长期可用的现代企业产品质感：

- 克制、清爽、低噪音
- 信息层级明确
- 高信息密度但不压迫
- 精致边框、少量阴影和清晰留白
- 键盘友好
- 状态表达明确
- 避免传统后台的重色块、廉价渐变和老旧表格风格

### 6.2 Design Tokens

基础 token：

```text
Surface Base       页面底色，浅灰白
Surface Raised     卡片、面板、弹窗背景
Surface Subtle     侧边栏、工具栏等次级区域

Text Primary       主要文本
Text Secondary     说明文本
Text Tertiary      辅助文本

Border Default     常规分割线
Border Strong      强调边框
Border Focus       焦点边框

Primary            品牌主色
Success            成功
Warning            警告
Danger             错误或高风险
Info               提示
```

一期默认浅色主题，但 token 按主题变量组织，为后续深色主题留空间。

排版：

```text
页面标题：18-20px，semibold
区块标题：14-16px，medium
正文：14px
辅助文本：12-13px
超小标识：11-12px
```

### 6.3 基础 UI 组件

```text
components/ui/
├── button/
├── card/
├── dialog/
├── drawer/
├── dropdown-menu/
├── form/
├── input/
├── select/
├── table/
├── tabs/
├── badge/
├── toast/
├── tooltip/
└── pagination/
```

这些组件来自 shadcn-vue，源码保存在项目内，可按自有设计语言修改。

### 6.4 企业业务组件

```text
components/business/
├── AppShell.vue
├── PageHeader.vue
├── DataToolbar.vue
├── DataTable.vue
├── FilterForm.vue
├── PaginationBar.vue
├── StatusBadge.vue
├── ConfirmDialog.vue
├── DetailDrawer.vue
├── EmptyState.vue
├── ErrorState.vue
├── LoadingState.vue
└── PermissionControl.vue
```

### 6.5 一期页面

```text
/login                         登录页
/                              工作台首页
/system/users                  用户管理
/system/roles                  角色管理
/system/menus                  菜单管理
/system/orgs                   组织管理
/system/configs                系统配置
/system/login-logs             登录日志
/system/operation-logs         操作日志
/profile                       个人中心
/403                           无权限
/404                           未找到
/500                           服务错误
```

工作台首页只做日常入口与系统摘要，不做数据分析大屏。

### 6.6 动态路由与权限

静态路由：

```text
/login
/403
/404
/500
```

动态路由由 `/api/me/menus` 构建。后端返回：

```json
{
  "name": "用户管理",
  "routePath": "/system/users",
  "componentKey": "system/users/index",
  "permission": "system:user:list",
  "children": []
}
```

前端维护：

```text
componentKey -> Vue Component
```

权限分三层：

1. 路由权限：控制页面是否可访问。
2. 操作权限：控制按钮与操作入口。
3. 接口权限：后端最终校验。

前端隐藏按钮只是体验优化，不是安全边界。

### 6.7 API 层

```text
api/
├── http.ts
├── auth.ts
├── me.ts
├── system/
│   ├── user.ts
│   ├── role.ts
│   ├── menu.ts
│   ├── org.ts
│   ├── config.ts
│   ├── login-log.ts
│   └── operation-log.ts
└── types/
```

统一处理：

- 自动携带 Access Token
- 401 后尝试刷新令牌
- 刷新失败跳转登录
- 403 显示无权限
- 500 显示系统错误
- 网络错误给出明确提示
- 统一解包 `Result<T>`

### 6.8 状态管理

```text
stores/
├── auth-store.ts
├── user-store.ts
├── permission-store.ts
├── app-store.ts
└── dict-store.ts
```

`dict-store` 仅为后续字典能力预留，一期能为空。

## 7. 数据模型

### 7.1 通用规范

- 系统表使用 `sys_` 前缀。
- 主键使用 `BIGINT`。
- ID 由应用层使用雪花 ID 生成。
- JSON 输出时把 `BIGINT` 序列化为字符串，避免 JavaScript 精度问题。
- 主数据表包含审计字段：`created_by`、`created_at`、`updated_by`、`updated_at`、`status`、`remark`。
- 时间使用 `DATETIME`，应用和连接明确时区。
- 表名、字段名使用小写下划线。

### 7.2 核心表

```text
sys_user              用户
sys_org               组织
sys_role              角色
sys_menu              菜单与权限
sys_user_role         用户角色
sys_role_menu         角色菜单
sys_config            系统配置
sys_login_log         登录日志
sys_operation_log     操作日志
sys_refresh_token     刷新令牌
```

### 7.3 关键字段

#### sys_user

```text
id
username
password_hash
nickname
email
phone
org_id
avatar_url
last_login_at
created_by
created_at
updated_by
updated_at
status
remark
```

唯一索引：`username`。普通索引：`org_id`、`status`。

#### sys_org

```text
id
parent_id
name
path
sort
status
```

索引：`parent_id`、`path`。

#### sys_role

```text
id
name
code
description
status
```

唯一索引：`code`。

#### sys_menu

```text
id
parent_id
name
type
route_path
component_key
permission
icon
sort
visible
status
```

规则：

- 菜单 `route_path` 唯一。
- 按钮权限 `permission` 唯一。
- 后端只返回 `component_key`。

#### sys_user_role / sys_role_menu

分别使用 `(user_id, role_id)` 和 `(role_id, menu_id)` 唯一索引。一个用户可有多个角色，权限取并集。

#### sys_config

```text
id
config_key
config_name
config_value
value_type
description
```

唯一索引：`config_key`。

#### sys_refresh_token

```text
id
user_id
token_hash
expires_at
created_at
revoked_at
replaced_by
user_agent
ip
```

索引：`token_hash` 唯一，`user_id`、`expires_at` 普通索引。

#### 日志表

登录日志记录用户、结果、失败原因、IP、User-Agent、登录时间。

操作日志记录 TraceId、用户、模块、动作、方法、路径、脱敏参数、响应码、异常、耗时、IP、User-Agent、时间。

日志表只允许插入和查询，不允许修改。

### 7.4 关键事务

必须使用事务：

- 创建用户并分配角色
- 更新用户并调整角色
- 删除角色并清理关联
- 分配角色菜单
- 删除菜单及子菜单关联

不应因日志失败回滚业务：

- 登录日志
- 操作日志

日志写入失败只记录系统错误。

## 8. 安全设计

### 8.1 密码与认证

- 密码使用 `BCryptPasswordEncoder`。
- 默认策略：至少 8 位，包含字母和数字，禁止与用户名相同。
- 一期不做密码历史、定期修改、找回和首次登录强制改密。
- 默认管理员初始密码来自环境变量或随机生成，禁止使用文档固定弱密码。
- 内置超级管理员角色不可删除，内置管理员不可禁用。

### 8.2 JWT

Access Token：

- 访问业务接口
- 短有效期，默认 2 小时
- 不保存数据库状态
- 不写入角色与权限，避免权限变更长期不生效

Refresh Token：

- 刷新 Access Token
- 默认 7 天
- 服务端保存哈希
- 支持旋转、废弃和登出
- 不进入 URL 或日志
- 本里程碑实现采用 Cookie 方案，并通过 `X-Meridian-Refresh: 1` 显式确认头防护 CSRF

推荐存储：

```text
Access Token：内存与自动刷新机制
Refresh Token：HttpOnly + Secure + SameSite Cookie
```

本里程碑的 Cookie 方案是唯一实现的刷新令牌存储方式。
### 8.3 接口权限

- 所有业务接口默认要求认证。
- 登录、健康检查和文档接口显式放行。
- 权限由 Spring Security 与 `@RequirePermission` 在后端校验。
- 前端隐藏按钮不是安全边界。
- 超级管理员通过角色标识识别，不硬编码用户名。

### 8.4 越权防护

删除、禁用、重置密码等操作除了检查权限编码，还必须校验资源状态和保护规则：

- 不能删除自己
- 普通管理员不能删除超级管理员
- 不能删除内置保留账号
- 删除组织前检查子组织和归属用户
- 删除角色和菜单前处理关联数据

### 8.5 CORS、Header 与注入防护

- 生产 CORS 只允许配置域名，禁止 `*` 与 `allowCredentials(true)` 组合。基础与生产配置默认无来源、不允许凭据；生产来源必须通过 `MERIDIAN_WEB_CORS_ALLOWED_ORIGINS` 显式提供，`dev` 才使用本地前端默认来源。
- 无状态 JWT API 可关闭传统 Session CSRF；本里程碑 Refresh Cookie 同时使用 `SameSite=Strict` 和自定义确认头 `X-Meridian-Refresh: 1`。
- 基础响应头：`X-Content-Type-Options`、`X-Frame-Options`、`Referrer-Policy`、`Cache-Control`。
- SQL 使用参数绑定，禁止拼接用户输入；动态排序字段必须白名单。
- 默认使用 Vue 安全插值，禁止 `v-html` 渲染用户输入。
- 分页大小、JSON 请求体和参数长度必须限制。

### 8.6 日志脱敏

禁止输出：

```text
password
oldPassword
newPassword
confirmPassword
accessToken
refreshToken
Authorization
Cookie
secret
```

手机号和邮箱在列表页默认脱敏，详情页按权限展示。

### 8.7 密钥管理

- JWT 密钥通过 `APP_SECURITY_JWT_SECRET` 环境变量注入。
- 生产环境禁止默认密钥。
- 启动时检查密钥长度，HMAC SHA-256 至少 256 位。
- `.env.example` 只提供占位符。
- 后续可演进为非对称密钥、Vault、KMS 或外部身份系统。

## 9. 测试与质量保障

### 9.1 后端

使用：

```text
JUnit 5
Mockito
AssertJ
Spring Boot Test
Testcontainers MySQL
MockMvc / WebTestClient
JaCoCo
Checkstyle
```

重点：

- 密码策略与登录规则
- Token 生成、解析、过期和旋转
- 用户、角色、菜单、组织业务规则
- 权限集合合并
- 越权保护
- Flyway 空库初始化
- 分页、审计字段、事务
- 统一错误结构

集成测试使用真实 MySQL 容器，不使用 H2 模拟 MySQL。

### 9.2 前端

使用：

```text
Vitest
Vue Test Utils
Playwright
ESLint
Prettier
TypeScript strict mode
```

重点：

- 权限判断
- 动态路由
- 菜单树转换
- API 解包与错误处理
- 表单校验
- DataTable 状态
- ConfirmDialog 行为
- 分页事件
- 登录与核心页面冒烟流程

Playwright 必须覆盖：

```text
默认管理员登录
进入工作台
进入用户管理
创建、编辑、禁用测试用户
退出登录

普通用户登录
看不到系统管理菜单
直接访问 /system/users 时进入 403
```

### 9.3 覆盖率与 CI

基础目标：

```text
后端整体：70%+
meridian-platform-core / meridian-platform-security：80%+
前端权限与工具逻辑：80%+
```

CI 至少包含：

```text
后端编译
后端单元测试
后端集成测试
OpenAPI 导出校验
前端安装
前端 lint
前端 typecheck
前端测试
前端构建
Playwright 冒烟测试
```

## 10. 本地开发、构建与部署

### 10.1 本地依赖

开发者需要：

```text
JDK 17+
Node.js 22 LTS
pnpm 9.9.0
Docker
Git
```

统一命令中，`make db-up` 使用 `docker compose up --wait mysql` 等待健康检查：

```bash
make setup
make db-up
make backend
make frontend
make test
make build
make clean
```

### 10.2 数据库

本地数据库：

```text
名称：meridian_framework
主机端口：默认 33061（容器端口仍为 3306）
字符集：utf8mb4
排序：utf8mb4_0900_ai_ci
时区：Asia/Shanghai
```

已初始化的 MySQL 数据卷不会自动改写既有账号密码；本地修改凭据时必须同步更新账号或重建开发数据卷。

Flyway 策略：

```text
base：默认关闭，不包含本地数据源默认值
dev：使用本地默认值并自动迁移；Testcontainers 集成测试显式开启迁移
prod：要求环境变量提供数据源并关闭迁移；发布流程显式执行迁移
```

### 10.3 启动与构建

后端（推荐）：

```bash
make backend
```

该命令导出根目录 `.env`，先执行 `./mvnw -DskipTests install`，再执行 `./mvnw spring-boot:run -pl meridian-server`。

前端：

```bash
cd frontend
pnpm install
pnpm dev
```

端口：

```text
backend: 8080
frontend: 5173
```

Vite 代理 `/api` 到后端。

后端构建：

```bash
./mvnw clean package
```

前端构建：

```bash
pnpm build
```

### 10.4 Docker 与部署

提供：

```text
backend/Dockerfile
frontend/Dockerfile
docker-compose.yml
```

后端镜像使用 Maven 构建层和 JRE 运行层。前端镜像使用 pnpm 构建层和 Nginx 运行层。

推荐部署：

```text
frontend/dist -> Nginx
/api          -> Spring Boot
```

后端只开放 `/actuator/health`，不暴露完整 Actuator。

### 10.5 配置与日志

配置文件：

```text
application.yml
application-dev.yml
application-test.yml
application-prod.yml
```

环境变量：

```text
MYSQL_HOST
MYSQL_PORT
MYSQL_DATABASE
MYSQL_USER
MYSQL_PASSWORD
MYSQL_ROOT_PASSWORD
SPRING_DATASOURCE_URL
SPRING_DATASOURCE_USERNAME
SPRING_DATASOURCE_PASSWORD
APP_SECURITY_JWT_SECRET
MERIDIAN_WEB_CORS_ALLOWED_ORIGINS
MERIDIAN_WEB_CORS_ALLOW_CREDENTIALS
```

日志包含 TraceId。生产日志使用 JSON。一期不强制接入 ELK / Loki，但为后续接入保留结构。

## 11. 实施路线图

### 里程碑一：工程骨架

目标：工程能启动，前后端能访问，数据库能初始化。

内容：Maven 多模块、Vue 工程、Tailwind、shadcn-vue、Docker MySQL、Flyway、统一响应、全局异常、OpenAPI、Vite 代理、基础 CI、README。

验收：

```text
MySQL 可启动
后端可启动
Flyway 可创建初始表
前端可打开登录页
前端可请求后端
```

### 里程碑二：认证与当前用户

内容：Spring Security、JWT、Refresh Token、登录、刷新、退出、登录日志、默认管理员、前端登录页、Token 管理、axios 拦截器。

验收：

```text
默认管理员可登录
错误密码返回统一错误
禁用用户不能登录
Access Token 可刷新
Refresh Token 旋转
退出后 Refresh Token 失效
登录后可进入工作台
```

### 里程碑三：RBAC 权限体系

内容：用户、角色、菜单、组织及关联表；权限与菜单接口；后端权限注解；前端权限存储、动态路由和按钮权限。

验收：

```text
超级管理员拥有全部菜单
普通用户只拥有授权菜单
无权限接口返回 403
直接访问未授权路由进入 403
按钮按权限隐藏或禁用
```

### 里程碑四：系统管理 MVP

执行时拆分为两个可验收子阶段：

- **4A 核心管理**：用户、角色、菜单、组织页面与 CRUD。
- **4B 收尾管理**：配置、登录日志、操作日志、个人中心、持久化浏览器测试。

内容：用户、角色、菜单、组织、配置、登录日志、操作日志、个人中心页面。

验收：

```text
所有核心管理页面可完成对应 CRUD 与授权操作
删除操作有保护规则
日志可查询
个人资料和密码可维护
```

### 里程碑五：专业工作台设计系统

内容：design tokens、AppShell、PageHeader、DataToolbar、DataTable、PaginationBar、StatusBadge、ConfirmDialog、DetailDrawer、状态组件、统一 Toast 与焦点样式。

验收：

```text
所有页面使用统一组件
加载、空数据、错误状态统一
页面视觉与交互一致
整体呈现现代专业工作台质感
```

### 里程碑六：质量与部署完善

内容：单元测试、集成测试、Testcontainers、Vitest、Playwright、Lint、Checkstyle、JaCoCo、Dockerfile、Nginx、CI、生产配置和文档。

验收：

```text
本地命令可启动依赖
所有测试与构建通过
前后端镜像可构建
生产配置无默认弱密钥
新成员可按文档启动项目
```

## 12. 一期完成定义

一期在以下条件全部满足时完成：

```text
1. Monorepo 工程结构稳定
2. MySQL 与 Flyway 初始化可用
3. Spring Boot 后端可启动
4. Vue 前端可启动
5. 默认管理员可登录
6. JWT 认证与刷新机制可用
7. RBAC 权限闭环可用
8. 用户、角色、菜单、组织、配置、日志页面可用
9. 专业工作台设计系统基础可用
10. 单元、集成、前端与冒烟测试可运行
11. Docker 构建与部署文档可用
12. 架构与开发规范文档完成
```

## 13. 后续演进

### 工程效率

- 代码生成器
- OpenAPI 类型自动生成
- CLI 脚手架
- 模板项目
- 模块创建命令

### 通用能力

- 字典管理
- 文件服务
- 消息通知
- 导入导出
- 缓存管理
- 数据权限

### 安全增强

- OAuth2 / OIDC / SSO
- LDAP / AD
- MFA
- 验证码
- 登录失败锁定
- 密码找回
- 审计增强

### 平台化

- 多环境管理
- 灰度发布
- 监控告警
- 日志平台
- 多租户
- 微服务演进

### AI 能力

AI 工作台和相关能力在后续阶段设计，不进入一期：

- AI 设计组件
- 任务摘要
- 智能表单填充
- 数据解释
- 审批建议
- 智能搜索
- Agent 操作建议
- AI 工作台布局
