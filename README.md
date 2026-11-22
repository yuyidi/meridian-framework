# Meridian Framework

Meridian Framework 是一套企业级全栈开发模板。一期目标是提供可复制、可启动、可测试的 Spring Boot + Vue 3 工程底座。

## 当前里程碑

里程碑 1 提供工程骨架：Maven 多模块后端、MySQL 与 Flyway、Vue 3 前端、Tailwind 专业工作台基础、shadcn-vue 兼容组件目录、本地 Docker 环境和基础 CI。

## 环境要求

- JDK 17+
- Node.js 20+
- pnpm 9+
- Docker
- Make

## 启动

```bash
cp .env.example .env
make db-up
cd backend && ./mvnw spring-boot:run -pl meridian-server
```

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

## 验证

```bash
make test
make build
```

## CI

GitHub Actions executes backend Maven verification, frontend Vitest, TypeScript typecheck, and production build.
