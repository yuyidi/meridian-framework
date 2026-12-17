# Meridian Framework

Meridian Framework 是一套企业级全栈开发模板。一期目标是提供可复制、可启动、可测试的 Spring Boot + Vue 3 工程底座。

## 当前里程碑

里程碑 1 提供工程骨架：Maven 多模块后端、MySQL 与 Flyway、Vue 3 前端、Tailwind 专业工作台基础、shadcn-vue 兼容组件目录、本地 Docker 环境和基础 CI。里程碑 3 在认证之上加入角色、菜单、动态路由、按钮权限和后端接口授权。里程碑 4 补齐系统管理、配置、日志、个人中心和 Playwright 浏览器回归测试。里程碑 5 建立专业工作台设计系统。里程碑 6 完成质量、镜像与部署准备。

## 环境要求

- JDK 17+
- Node.js 22 LTS
- pnpm 9.9.0（由 `frontend/package.json` 的 `packageManager` 锁定）
- Docker
- Make

## 本地配置

首次启动先复制示例配置，再按需修改：

```bash
cp .env.example .env
```

`.env` 驱动 Docker Compose 和 Spring `dev` 配置，包括数据库主机、端口（默认 `33061`，避免与本机 MySQL `3306` 冲突）、名称、用户、密码、root 密码与 CORS 配置。示例值仅用于本地开发，不能用于生产。

注意：MySQL 首次创建数据卷时写入账号。若之后修改本地密码，需要同步修改 MySQL 账号，或仅清空开发数据卷后重新初始化。

## 启动

推荐从仓库根目录执行：

```bash
make db-up
make backend
```

`make db-up` 使用 `docker compose up --wait mysql`，会等待 MySQL 健康检查通过后才返回。`make backend` 会导出根目录 `.env`，先用 `./mvnw -DskipTests install` 安装全部 Maven 模块，再用 `./mvnw spring-boot:run -pl meridian-server` 启动服务。

另开终端：

```bash
cd frontend
pnpm install
pnpm dev
```

访问：

- 前端：http://localhost:5173
- 后端健康检查：http://localhost:8080/actuator/health
- API 文档：http://localhost:8080/swagger-ui.html

## Architecture overview

See [docs/architecture-overview.md](docs/architecture-overview.md) for the repository layout, backend Maven modules, platform and business-module responsibilities, database model, frontend structure, security flow, data-permission flow, testing, and CI/CD boundaries.

## Authentication

See [docs/authentication.md](docs/authentication.md).

Local login:

1. Set `MERIDIAN_INITIAL_ADMIN_USERNAME` and `MERIDIAN_INITIAL_ADMIN_PASSWORD` in `.env`.
2. Start MySQL and backend.
3. Open http://localhost:5173/login.
4. Sign in with the configured initial administrator.

Before the first dev startup, set a local initial administrator password in `.env`:

```dotenv
MERIDIAN_INITIAL_ADMIN_USERNAME=admin
MERIDIAN_INITIAL_ADMIN_PASSWORD=<local-strong-password>
```

The initializer runs only when there are no active users in `sys_user` and the `dev` profile is active.

## Authorization

See [docs/authorization.md](docs/authorization.md) for the role/menu/permission model, frontend route and button behavior, backend enforcement, assignment APIs, and Milestone 4 boundary. The generated API and role matrix is maintained in [docs/rbac-permission-matrix.md](docs/rbac-permission-matrix.md).

## Data permissions

See [docs/data-permissions.md](docs/data-permissions.md) for the four role-based data scopes, effective-scope precedence, supported system APIs, row filters, mutation guards, error behavior, and testing. The known limitations and residual risks are tracked in [docs/known-limitations.md](docs/known-limitations.md).

## System management

See [docs/system-management.md](docs/system-management.md) for organization, role, menu, user, configuration, login-log, and operation-log management.

See [docs/global-dictionary.md](docs/global-dictionary.md) for the global dictionary data model, APIs, permissions, management page, and reusable `DictSelect`.

## Profile, configuration, and logs

See [docs/profile-and-logs.md](docs/profile-and-logs.md) for system configuration, login/operation logs, profile editing, password change, and Playwright browser regression testing.

## Workbench design system

See [docs/workbench-design-system.md](docs/workbench-design-system.md) for design tokens, AppShell, page headers, toolbars, tables, pagination, state messages, drawers, dialogs, and toast feedback.

## Deployment

See [docs/deployment.md](docs/deployment.md) for production images, environment variables, Nginx, database migrations, and security requirements.

## 配置与迁移

- 基础 `application.yml` 不包含本地数据库凭据，并默认关闭 Flyway。
- `dev` profile 使用 `.env` 可覆盖的本地默认值，并自动执行 Flyway 迁移。
- 集成测试显式开启 Flyway，并使用 Testcontainers MySQL。
- `prod` profile 要求所有数据源值来自环境变量，并关闭 Flyway；发布流程必须显式执行迁移。

## 验证

```bash
docker compose config --quiet
cd backend && ./mvnw verify
cd ../frontend && pnpm lint && pnpm test && pnpm typecheck && pnpm build
cd .. && git diff --check
git status --short
```

Browser regression requires a healthy local MySQL/backend and installed Chrome:

```bash
cd frontend
pnpm test:e2e
```

## CI

GitHub Actions 使用 Java 17、Node 22 和 pnpm 9.9.0，执行后端 Maven verification、前端 ESLint lint、Vitest、TypeScript typecheck、production build、Docker Compose 校验，以及后端/前端镜像构建。当前工作流是 CI；仓库还没有完整的 CD/release 流水线。
