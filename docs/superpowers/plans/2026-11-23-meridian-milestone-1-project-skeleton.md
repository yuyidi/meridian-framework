# Meridian Framework Milestone 1: Project Skeleton Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build the runnable Meridian Framework Monorepo skeleton with a compiling multi-module Spring Boot backend, initialized MySQL schema, Vue 3 professional workbench frontend, local Docker environment, and CI baseline.

**Architecture:** The repository is one template project. The backend is a Maven multi-module Spring Boot application with `platform`, `module`, and `server` boundaries. The frontend is a Vue 3 + TypeScript + Tailwind application using a shadcn-vue-compatible component layer. The first vertical slice proves compilation, database initialization, health access, and frontend-to-backend communication.

**Tech Stack:** Java 17, Spring Boot 4.1.3, Maven, MySQL 8, Flyway, MyBatis-Plus, Vue 3, TypeScript, Vite, Tailwind CSS 4, shadcn-vue conventions, Reka UI, Pinia, Vue Router, Vitest, Docker Compose, GitHub Actions.

**Spec:** `docs/superpowers/specs/2026-11-22-meridian-framework-design.md`

> **Final-review correction (authoritative):** the implementation uses Java 17, Spring Boot 4.1.3, SpringDoc OpenAPI 3.1.1, MyBatis-Plus 3.5.17 via `mybatis-plus-spring-boot4-starter` (plus the 3.5.17 JSQLParser module), Node.js 22 LTS, and pnpm 9.9.0. `make backend` exports root `.env`, installs the full Maven reactor, then starts `meridian-server`; `make db-up` waits for MySQL health. Base configuration contains no local credentials and disables Flyway; dev/test own automatic/explicit migration behavior; production disables Flyway and requires environment datasource values.

## Global Constraints

- Repository and root directory name: `meridian-framework`.
- Product name: `Meridian Framework`.
- Database name: `meridian_framework`.
- Maven groupId: `com.meridian`.
- Java base package: `com.meridian`.
- Backend startup module: `meridian-server`.
- Frontend application name: `meridian-web`.
- Maven modules use `meridian-platform-*`, `meridian-module-*`, and `meridian-server`.
- Platform packages are `com.meridian.platform.*`.
- Business module packages are `com.meridian.modules.*`.
- Server package is `com.meridian.server`.
- Backend runs on port `8080`; frontend dev server runs on port `5173`.
- Vite proxies `/api` to `http://localhost:8080`.
- MySQL uses `utf8mb4`, `utf8mb4_0900_ai_ci`, and timezone `Asia/Shanghai`.
- Java compilation level is 17; TypeScript uses strict mode.
- Secrets are not committed. `.env.example` contains only local development values.
- Every task must leave `git diff --check` clean and end with a Git commit.

## File Structure

- Repository: `.gitignore`, `.env.example`, `docker-compose.yml`, `Makefile`, `README.md`, `.github/workflows/ci.yml`.
- Backend: Maven parent, eight Meridian modules, core response/error classes, web exception/OpenAPI configuration, MyBatis-Plus pagination, server application, health API, application YAML, and Flyway schema.
- Frontend: package/config files, Tailwind tokens, router, Pinia, API client, shadcn-vue-compatible primitives, auth/workbench layouts, and milestone pages.

---

### Task 1: Repository Tooling and Local Environment

**Files:**
- Create: `.gitignore`
- Create: `.env.example`
- Create: `docker-compose.yml`
- Create: `Makefile`
- Create: `README.md`

**Interfaces:**
- Consumes: Git repository.
- Produces: `make db-up`, `make backend`, `make frontend`, `make test`, `make build`; MySQL service `mysql`.

- [ ] **Step 1: Create repository utility files**

Create `.gitignore`:

```gitignore
.env
.env.local
.env.*.local
backend/**/target/
*.class
*.jar
!.mvn/wrapper/maven-wrapper.jar
node_modules/
frontend/dist/
frontend/coverage/
coverage/
jacoco.exec
.idea/
.vscode/
*.iml
.DS_Store
logs/
*.log
```

Create `.env.example`:

```dotenv
MYSQL_HOST=127.0.0.1
MYSQL_PORT=33061
MYSQL_DATABASE=meridian_framework
MYSQL_USER=meridian
MYSQL_PASSWORD=meridian_local_password
MYSQL_ROOT_PASSWORD=meridian_local_root_password
SPRING_PROFILES_ACTIVE=dev
MERIDIAN_WEB_CORS_ALLOWED_ORIGINS=http://localhost:5173
MERIDIAN_WEB_CORS_ALLOW_CREDENTIALS=true
APP_SECURITY_JWT_SECRET=change-this-secret-before-any-real-deployment
```

Create `docker-compose.yml`:

```yaml
services:
  mysql:
    image: mysql:8.0
    container_name: meridian-mysql
    command:
      - --character-set-server=utf8mb4
      - --collation-server=utf8mb4_0900_ai_ci
      - --default-time-zone=+08:00
    environment:
      MYSQL_ROOT_PASSWORD: ${MYSQL_ROOT_PASSWORD:-meridian_local_root_password}
      MYSQL_DATABASE: ${MYSQL_DATABASE:-meridian_framework}
      MYSQL_USER: ${MYSQL_USER:-meridian}
      MYSQL_PASSWORD: ${MYSQL_PASSWORD:-meridian_local_password}
      TZ: Asia/Shanghai
    ports:
      - "${MYSQL_PORT:-33061}:3306"
    volumes:
      - meridian-mysql-data:/var/lib/mysql
    healthcheck:
      test: ["CMD-SHELL", "mysql --protocol=tcp -h 127.0.0.1 -u\"$$MYSQL_USER\" -p\"$$MYSQL_PASSWORD\" -e \"SELECT 1\""]
      interval: 5s
      timeout: 5s
      retries: 20
      start_period: 10s
volumes:
  meridian-mysql-data:
```


Create `Makefile`:

```makefile
SHELL := /bin/bash
BACKEND_DIR := backend
FRONTEND_DIR := frontend

.PHONY: setup db-up db-down backend frontend test build clean

setup:
	cp -n .env.example .env || true
	$(MAKE) db-up
	cd $(FRONTEND_DIR) && pnpm install

db-up:
	docker compose up --wait mysql

db-down:
	docker compose stop mysql

backend:
	@test -f .env || cp .env.example .env
	@set -a; . ./.env; set +a; \
	export SPRING_PROFILES_ACTIVE="$${SPRING_PROFILES_ACTIVE:-dev}"; \
	cd $(BACKEND_DIR) && ./mvnw -DskipTests install && ./mvnw spring-boot:run -pl meridian-server

frontend:
	cd $(FRONTEND_DIR) && pnpm dev

test:
	cd $(BACKEND_DIR) && ./mvnw verify
	cd $(FRONTEND_DIR) && pnpm test

build:
	cd $(BACKEND_DIR) && ./mvnw clean package
	cd $(FRONTEND_DIR) && pnpm build

clean:
	cd $(BACKEND_DIR) && ./mvnw clean
	rm -rf $(FRONTEND_DIR)/dist $(FRONTEND_DIR)/coverage
```


Create `README.md`:

```markdown
# Meridian Framework

Meridian Framework 是一套企业级全栈开发模板。一期目标是提供可复制、可启动、可测试的 Spring Boot + Vue 3 工程底座。

## 当前里程碑

里程碑 1 提供工程骨架：Maven 多模块后端、MySQL 与 Flyway、Vue 3 前端、Tailwind 专业工作台基础、shadcn-vue 兼容组件目录、本地 Docker 环境和基础 CI。

## 环境要求

- JDK 17+
- Node.js 22 LTS
- pnpm 9.9.0
- Docker
- Make

## 启动

```bash
cp .env.example .env
make db-up
make backend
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
```

- [ ] **Step 2: Verify files and YAML syntax**

Run: `git diff --check && docker compose config --quiet`  
Expected: no output and exit code 0.

- [ ] **Step 3: Commit**

```bash
git add .gitignore .env.example docker-compose.yml Makefile README.md
git commit -m "chore: add Meridian local environment baseline"
```

---

### Task 2: Maven Multi-Module Skeleton

**Files:**
- Create: `backend/pom.xml`
- Create all module POM files under `backend/platform` and `backend/modules`
- Create: `backend/meridian-server/pom.xml`
- Create Maven wrapper files under `backend/.mvn/wrapper`, `backend/mvnw`, and `backend/mvnw.cmd`
- Create one package marker test per module

**Interfaces:**
- Produces Maven parent `com.meridian:meridian-parent:0.1.0-SNAPSHOT` and command `./mvnw test`.

- [ ] **Step 1: Create the parent**

`backend/pom.xml`:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
  <modelVersion>4.0.0</modelVersion>
  <parent>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-parent</artifactId>
    <version>4.1.3</version>
    <relativePath/>
  </parent>
  <groupId>com.meridian</groupId>
  <artifactId>meridian-parent</artifactId>
  <version>0.1.0-SNAPSHOT</version>
  <packaging>pom</packaging>
  <name>Meridian Framework</name>
  <modules>
    <module>platform/meridian-platform-core</module>
    <module>platform/meridian-platform-web</module>
    <module>platform/meridian-platform-data</module>
    <module>platform/meridian-platform-security</module>
    <module>platform/meridian-platform-logging</module>
    <module>modules/meridian-module-system</module>
    <module>modules/meridian-module-auth</module>
    <module>meridian-server</module>
  </modules>
  <properties>
    <java.version>17</java.version>
    <maven.compiler.release>17</maven.compiler.release>
    <mybatis-plus.version>3.5.17</mybatis-plus.version>
    <springdoc.version>3.1.1</springdoc.version>
  </properties>
  <dependencyManagement>
    <dependencies>
      <dependency>
        <groupId>com.baomidou</groupId>
        <artifactId>mybatis-plus-spring-boot4-starter</artifactId>
        <version>${mybatis-plus.version}</version>
      </dependency>
      <dependency>
        <groupId>org.springdoc</groupId>
        <artifactId>springdoc-openapi-starter-webmvc-ui</artifactId>
        <version>${springdoc.version}</version>
      </dependency>
    </dependencies>
  </dependencyManagement>
</project>
```

- [ ] **Step 2: Create module POMs**

Platform and business modules use this parent relationship:

```xml
<parent>
  <groupId>com.meridian</groupId>
  <artifactId>meridian-parent</artifactId>
  <version>0.1.0-SNAPSHOT</version>
  <relativePath>../../pom.xml</relativePath>
</parent>
```

`backend/meridian-server/pom.xml` is one directory below the parent and uses:

```xml
<parent>
  <groupId>com.meridian</groupId>
  <artifactId>meridian-parent</artifactId>
  <version>0.1.0-SNAPSHOT</version>
  <relativePath>../pom.xml</relativePath>
</parent>
```

Use these artifacts and dependencies:

```text
meridian-platform-core: spring-boot-starter-test(test)
meridian-platform-web: platform-core, spring-boot-starter-web, validation, springdoc
meridian-platform-data: mybatis-plus starter, mysql-connector-j, flyway-core, flyway-mysql
meridian-platform-security: platform-core
meridian-platform-logging: platform-core
meridian-module-system: platform-core, platform-data
meridian-module-auth: platform-core, platform-security
meridian-server: all modules above, actuator, Boot plugin, Testcontainers tests
```

Marker test template:

```java
package com.meridian.platform.core;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PackageMarkerTest {
    @Test
    void moduleUsesMeridianBasePackage() {
        assertThat(PackageMarkerTest.class.getPackageName()).isEqualTo("com.meridian.platform.core");
    }
}
```

Use package names `com.meridian.platform.web`, `com.meridian.platform.data`, `com.meridian.platform.security`, `com.meridian.platform.logging`, `com.meridian.modules.system`, `com.meridian.modules.auth`, and `com.meridian.server`.

- [ ] **Step 3: Install wrapper**

Run: `cd backend && mvn wrapper:wrapper -Dmaven=3.9.9`

- [ ] **Step 4: Verify**

Run: `cd backend && ./mvnw test`  
Expected: `BUILD SUCCESS`.

- [ ] **Step 5: Commit**

```bash
git add backend
git commit -m "build: create Meridian Maven module skeleton"
```

---

### Task 3: Core Result and Error Model

Success `code` is the JSON number `0`; failure `code` is a stable string such as `COMMON_0001`. The runtime representation therefore stores `Object`, not `String`.

**Files:**
- Create: `backend/platform/meridian-platform-core/src/main/java/com/meridian/platform/core/result/Result.java`
- Create: `backend/platform/meridian-platform-core/src/main/java/com/meridian/platform/core/result/PageResult.java`
- Create: `backend/platform/meridian-platform-core/src/main/java/com/meridian/platform/core/error/ErrorCode.java`
- Create: `backend/platform/meridian-platform-core/src/main/java/com/meridian/platform/core/error/StandardErrorCode.java`
- Create: `backend/platform/meridian-platform-core/src/main/java/com/meridian/platform/core/exception/BusinessException.java`
- Test: `ResultTest.java`, `PageResultTest.java`

**Interfaces:**
- Produces `Result.success()`, `Result.success(T)`, `Result.failure(ErrorCode,String,String)`, `PageResult.of(...)`, and `BusinessException`.

- [ ] **Step 1: Write failing tests**

`ResultTest.java`:

```java
package com.meridian.platform.core.result;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ResultTest {
    @Test
    void successUsesZeroCodeAndData() {
        Result<String> result = Result.success("healthy");
        assertThat(result.getCode()).isZero();
        assertThat(result.getMessage()).isEqualTo("success");
        assertThat(result.getData()).isEqualTo("healthy");
        assertThat(result.getTraceId()).isNull();
    }
}
```

`PageResultTest.java`:

```java
package com.meridian.platform.core.result;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PageResultTest {
    @Test
    void ofCreatesStablePaginationShape() {
        PageResult<String> result = PageResult.of(List.of("a", "b"), 11, 1, 2);
        assertThat(result.getRecords()).containsExactly("a", "b");
        assertThat(result.getTotal()).isEqualTo(11);
        assertThat(result.getPage()).isEqualTo(1);
        assertThat(result.getSize()).isEqualTo(2);
    }
}
```

- [ ] **Step 2: Verify failure**

Run: `cd backend && ./mvnw -pl platform/meridian-platform-core test`  
Expected: compilation failure because classes do not exist.

- [ ] **Step 3: Implement classes**

```java
package com.meridian.platform.core.error;

public interface ErrorCode {
    String getCode();
}
```

```java
package com.meridian.platform.core.error;

public enum StandardErrorCode implements ErrorCode {
    COMMON_SYSTEM_ERROR("COMMON_0001"),
    COMMON_VALIDATION_ERROR("COMMON_0002"),
    AUTH_UNAUTHORIZED("AUTH_1002"),
    AUTH_FORBIDDEN("AUTH_1003");

    private final String code;

    StandardErrorCode(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
```

```java
package com.meridian.platform.core.result;

import java.util.List;

public final class PageResult<T> {
    private final List<T> records;
    private final long total;
    private final int page;
    private final int size;

    private PageResult(List<T> records, long total, int page, int size) {
        this.records = List.copyOf(records);
        this.total = total;
        this.page = page;
        this.size = size;
    }

    public static <T> PageResult<T> of(List<T> records, long total, int page, int size) {
        return new PageResult<>(records, total, page, size);
    }

    public List<T> getRecords() { return records; }
    public long getTotal() { return total; }
    public int getPage() { return page; }
    public int getSize() { return size; }
}
```

```java
package com.meridian.platform.core.result;

import com.meridian.platform.core.error.ErrorCode;

public final class Result<T> {
    private final Object code;
    private final String message;
    private final T data;
    private final String traceId;

    private Result(Object code, String message, T data, String traceId) {
        this.code = code;
        this.message = message;
        this.data = data;
        this.traceId = traceId;
    }

    public static Result<Void> success() { return success(null); }

    public static <T> Result<T> success(T data) {
        return new Result<>(0, "success", data, null);
    }

    public static <T> Result<T> failure(ErrorCode errorCode, String message, String traceId) {
        return new Result<>(errorCode.getCode(), message, null, traceId);
    }

    public Object getCode() { return code; }
    public String getMessage() { return message; }
    public T getData() { return data; }
    public String getTraceId() { return traceId; }
}
```

```java
package com.meridian.platform.core.exception;

import com.meridian.platform.core.error.ErrorCode;

public class BusinessException extends RuntimeException {
    private final ErrorCode errorCode;

    public BusinessException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public ErrorCode getErrorCode() { return errorCode; }
}
```

- [ ] **Step 4: Verify pass**

Run: `cd backend && ./mvnw -pl platform/meridian-platform-core test`  
Expected: `BUILD SUCCESS`.

- [ ] **Step 5: Commit**

```bash
git add backend/platform/meridian-platform-core
git commit -m "feat: add Meridian core response model"
```

---

### Task 4: Web Exception and OpenAPI Baseline

**Files:**
- Create: `platform-web/.../exception/GlobalExceptionHandler.java`
- Create: `platform-web/.../config/OpenApiConfig.java`
- Create: `platform-web/.../config/WebCorsProperties.java`
- Test: `GlobalExceptionHandlerTest.java`

**Interfaces:**
- Produces handlers for `BusinessException`, `MethodArgumentNotValidException`, and unexpected `Exception`.

- [ ] **Step 1: Write failing test**

```java
package com.meridian.platform.web.exception;

import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.core.result.Result;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void businessExceptionUsesErrorCodeAndRequestTraceId() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("traceId", "trace-1");

        Result<Void> result = handler.handleBusinessException(
            new BusinessException(StandardErrorCode.AUTH_FORBIDDEN, "No permission"), request);

        assertThat(result.getCode()).isEqualTo("AUTH_1003");
        assertThat(result.getMessage()).isEqualTo("No permission");
        assertThat(result.getTraceId()).isEqualTo("trace-1");
    }
}
```

- [ ] **Step 2: Verify failure**

Run: `cd backend && ./mvnw -pl platform/meridian-platform-web test`  
Expected: compilation failure.

- [ ] **Step 3: Implement**

`GlobalExceptionHandler.java`:

```java
package com.meridian.platform.web.exception;

import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.core.result.Result;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import jakarta.servlet.http.HttpServletRequest;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BusinessException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handleBusinessException(BusinessException ex, HttpServletRequest request) {
        return Result.failure(ex.getErrorCode(), ex.getMessage(), traceId(request));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        return Result.failure(
            StandardErrorCode.COMMON_VALIDATION_ERROR,
            "Request validation failed",
            traceId(request)
        );
    }

    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public Result<Void> handleUnexpected(Exception ex, HttpServletRequest request) {
        String traceId = traceId(request);
        log.error("Unhandled request error traceId={}", traceId, ex);
        return Result.failure(StandardErrorCode.COMMON_SYSTEM_ERROR, "System error", traceId);
    }

    private String traceId(HttpServletRequest request) {
        Object traceId = request.getAttribute("traceId");
        return traceId == null ? null : String.valueOf(traceId);
    }
}
```

`OpenApiConfig.java`:

```java
package com.meridian.platform.web.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {
    @Bean
    public OpenAPI meridianOpenApi() {
        return new OpenAPI().info(new Info()
            .title("Meridian Framework API")
            .description("Meridian enterprise framework API")
            .version("v0.1"));
    }
}
```

`WebCorsProperties.java`:

```java
package com.meridian.platform.web.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "meridian.web.cors")
public record WebCorsProperties(String[] allowedOrigins) {
    public WebCorsProperties {
        allowedOrigins = allowedOrigins == null ? new String[0] : allowedOrigins.clone();
    }
    public String[] allowedOrigins() { return allowedOrigins.clone(); }
}
```

- [ ] **Step 4: Verify**

Run: `cd backend && ./mvnw -pl platform/meridian-platform-web test`  
Expected: `BUILD SUCCESS`.

- [ ] **Step 5: Commit**

```bash
git add backend/platform/meridian-platform-web
git commit -m "feat: add Meridian web baseline"
```

---

### Task 5: Data Configuration and Initial Schema

**Files:**
- Create: `platform-data/.../config/MybatisPlusConfig.java`
- Create: `backend/meridian-server/src/main/resources/db/migration/V1__init_schema.sql`
- Test: `MybatisPlusConfigTest.java`

**Interfaces:**
- Produces pagination interceptor and all ten `sys_*` tables.

- [ ] **Step 1: Write failing test**

```java
package com.meridian.platform.data.config;

import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MybatisPlusConfigTest {
    @Test
    void paginationInterceptorIsCreatedForMysql() {
        assertThat(new MybatisPlusConfig().meridianPaginationInterceptor()).isNotNull();
    }
}
```

- [ ] **Step 2: Verify failure**

Run: `cd backend && ./mvnw -pl platform/meridian-platform-data test`  
Expected: compilation failure.

- [ ] **Step 3: Implement data config**

```java
package com.meridian.platform.data.config;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MybatisPlusConfig {
    @Bean
    public PaginationInnerInterceptor meridianPaginationInterceptor() {
        PaginationInnerInterceptor interceptor = new PaginationInnerInterceptor(DbType.MYSQL);
        interceptor.setMaxLimit(200L);
        return interceptor;
    }

    @Bean
    public MybatisPlusInterceptor meridianMybatisPlusInterceptor(PaginationInnerInterceptor pagination) {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(pagination);
        return interceptor;
    }
}
```

- [ ] **Step 4: Create schema**

Create `V1__init_schema.sql`. Order tables as `sys_org`, `sys_user`, `sys_role`, `sys_menu`, `sys_user_role`, `sys_role_menu`, `sys_config`, `sys_login_log`, `sys_operation_log`, `sys_refresh_token`.

Required columns and indexes:

```sql
CREATE TABLE sys_org (
  id BIGINT NOT NULL PRIMARY KEY,
  parent_id BIGINT NULL,
  name VARCHAR(128) NOT NULL,
  path VARCHAR(512) NOT NULL,
  sort INT NOT NULL DEFAULT 0,
  created_by BIGINT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_by BIGINT NULL,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  status TINYINT NOT NULL DEFAULT 1,
  remark VARCHAR(500) NULL,
  deleted TINYINT NOT NULL DEFAULT 0,
  CONSTRAINT fk_sys_org_parent FOREIGN KEY (parent_id) REFERENCES sys_org(id),
  INDEX idx_sys_org_parent(parent_id),
  INDEX idx_sys_org_path(path)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
```

```sql
CREATE TABLE sys_user (
  id BIGINT NOT NULL PRIMARY KEY,
  username VARCHAR(64) NOT NULL,
  password_hash VARCHAR(100) NOT NULL,
  nickname VARCHAR(64) NOT NULL,
  email VARCHAR(128) NULL,
  phone VARCHAR(32) NULL,
  org_id BIGINT NULL,
  avatar_url VARCHAR(512) NULL,
  last_login_at DATETIME NULL,
  created_by BIGINT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_by BIGINT NULL,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  status TINYINT NOT NULL DEFAULT 1,
  remark VARCHAR(500) NULL,
  deleted TINYINT NOT NULL DEFAULT 0,
  CONSTRAINT uk_sys_user_username UNIQUE(username),
  CONSTRAINT fk_sys_user_org FOREIGN KEY (org_id) REFERENCES sys_org(id),
  INDEX idx_sys_user_org(org_id),
  INDEX idx_sys_user_status(status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
```

```sql
CREATE TABLE sys_role (
  id BIGINT NOT NULL PRIMARY KEY,
  name VARCHAR(64) NOT NULL,
  code VARCHAR(64) NOT NULL,
  description VARCHAR(500) NULL,
  created_by BIGINT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_by BIGINT NULL,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  status TINYINT NOT NULL DEFAULT 1,
  remark VARCHAR(500) NULL,
  deleted TINYINT NOT NULL DEFAULT 0,
  CONSTRAINT uk_sys_role_code UNIQUE(code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
```

```sql
CREATE TABLE sys_menu (
  id BIGINT NOT NULL PRIMARY KEY,
  parent_id BIGINT NULL,
  name VARCHAR(64) NOT NULL,
  type TINYINT NOT NULL,
  route_path VARCHAR(255) NULL,
  component_key VARCHAR(255) NULL,
  permission VARCHAR(128) NULL,
  icon VARCHAR(64) NULL,
  sort INT NOT NULL DEFAULT 0,
  visible TINYINT NOT NULL DEFAULT 1,
  created_by BIGINT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_by BIGINT NULL,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  status TINYINT NOT NULL DEFAULT 1,
  remark VARCHAR(500) NULL,
  deleted TINYINT NOT NULL DEFAULT 0,
  CONSTRAINT fk_sys_menu_parent FOREIGN KEY (parent_id) REFERENCES sys_menu(id),
  CONSTRAINT uk_sys_menu_route UNIQUE(route_path),
  CONSTRAINT uk_sys_menu_permission UNIQUE(permission),
  INDEX idx_sys_menu_parent(parent_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
```

```sql
CREATE TABLE sys_user_role (
  id BIGINT NOT NULL PRIMARY KEY,
  user_id BIGINT NOT NULL,
  role_id BIGINT NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT uk_sys_user_role UNIQUE(user_id, role_id),
  CONSTRAINT fk_sys_user_role_user FOREIGN KEY (user_id) REFERENCES sys_user(id),
  CONSTRAINT fk_sys_user_role_role FOREIGN KEY (role_id) REFERENCES sys_role(id),
  INDEX idx_sys_user_role_role(role_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
```

```sql
CREATE TABLE sys_role_menu (
  id BIGINT NOT NULL PRIMARY KEY,
  role_id BIGINT NOT NULL,
  menu_id BIGINT NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT uk_sys_role_menu UNIQUE(role_id, menu_id),
  CONSTRAINT fk_sys_role_menu_role FOREIGN KEY (role_id) REFERENCES sys_role(id),
  CONSTRAINT fk_sys_role_menu_menu FOREIGN KEY (menu_id) REFERENCES sys_menu(id),
  INDEX idx_sys_role_menu_menu(menu_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
```

```sql
CREATE TABLE sys_config (
  id BIGINT NOT NULL PRIMARY KEY,
  config_key VARCHAR(128) NOT NULL,
  config_name VARCHAR(128) NOT NULL,
  config_value VARCHAR(1000) NOT NULL,
  value_type VARCHAR(32) NOT NULL DEFAULT 'string',
  description VARCHAR(500) NULL,
  updated_by BIGINT NULL,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT uk_sys_config_key UNIQUE(config_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
```

```sql
CREATE TABLE sys_login_log (
  id BIGINT NOT NULL PRIMARY KEY,
  username VARCHAR(64) NOT NULL,
  user_id BIGINT NULL,
  login_result VARCHAR(32) NOT NULL,
  failure_reason VARCHAR(255) NULL,
  ip VARCHAR(64) NULL,
  user_agent VARCHAR(512) NULL,
  login_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_sys_login_log_user(user_id, login_at),
  INDEX idx_sys_login_log_username(username, login_at),
  INDEX idx_sys_login_log_time(login_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
```

```sql
CREATE TABLE sys_operation_log (
  id BIGINT NOT NULL PRIMARY KEY,
  trace_id VARCHAR(64) NULL,
  user_id BIGINT NULL,
  username VARCHAR(64) NULL,
  module VARCHAR(64) NOT NULL,
  action VARCHAR(128) NOT NULL,
  method VARCHAR(16) NOT NULL,
  path VARCHAR(512) NOT NULL,
  request_params TEXT NULL,
  response_code VARCHAR(64) NULL,
  error_message VARCHAR(1000) NULL,
  cost_ms BIGINT NOT NULL,
  ip VARCHAR(64) NULL,
  user_agent VARCHAR(512) NULL,
  operation_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_sys_operation_log_user(user_id, operation_at),
  INDEX idx_sys_operation_log_action(module, action),
  INDEX idx_sys_operation_log_time(operation_at),
  INDEX idx_sys_operation_log_trace(trace_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
```

```sql
CREATE TABLE sys_refresh_token (
  id BIGINT NOT NULL PRIMARY KEY,
  user_id BIGINT NOT NULL,
  token_hash VARCHAR(128) NOT NULL,
  expires_at DATETIME NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  revoked_at DATETIME NULL,
  replaced_by BIGINT NULL,
  user_agent VARCHAR(512) NULL,
  ip VARCHAR(64) NULL,
  CONSTRAINT uk_sys_refresh_token_hash UNIQUE(token_hash),
  CONSTRAINT fk_sys_refresh_token_user FOREIGN KEY (user_id) REFERENCES sys_user(id),
  INDEX idx_sys_refresh_token_user(user_id),
  INDEX idx_sys_refresh_token_expires(expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
```

- [ ] **Step 5: Verify data module**

Run: `cd backend && ./mvnw -pl platform/meridian-platform-data test`  
Expected: `BUILD SUCCESS`.

- [ ] **Step 6: Commit**

```bash
git add backend/platform/meridian-platform-data backend/meridian-server/src/main/resources/db/migration
git commit -m "feat: add Meridian initial schema"
```

---

### Task 6: Server Assembly, Health API, and Database Integration

**Files:**
- Create: `meridian-server/.../MeridianServerApplication.java`
- Create: `meridian-server/.../health/HealthController.java`
- Create: `meridian-server/.../health/HealthResponse.java`
- Create: `application.yml`, `application-dev.yml`, `application-prod.yml`
- Test: `HealthControllerTest.java`, `MeridianServerApplicationTests.java`

**Interfaces:**
- Produces Spring Boot main class, `GET /api/health`, and Flyway integration test.

- [ ] **Step 1: Write failing health test**

```java
package com.meridian.server.health;

import com.meridian.platform.core.result.Result;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HealthControllerTest {
    @Test
    void healthReturnsServiceNameAndStatus() {
        Result<HealthResponse> result = new HealthController().health();
        assertThat(result.getData().service()).isEqualTo("meridian-framework");
        assertThat(result.getData().status()).isEqualTo("UP");
    }
}
```

- [ ] **Step 2: Verify failure**

Run: `cd backend && ./mvnw -pl meridian-server test`  
Expected: compilation failure.

- [ ] **Step 3: Implement server and health**

```java
package com.meridian.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication(scanBasePackages = "com.meridian")
@ConfigurationPropertiesScan(basePackages = "com.meridian")
public class MeridianServerApplication {
    public static void main(String[] args) {
        SpringApplication.run(MeridianServerApplication.class, args);
    }
}
```

```java
package com.meridian.server.health;

public record HealthResponse(String service, String status) {}
```

```java
package com.meridian.server.health;

import com.meridian.platform.core.result.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class HealthController {
    @GetMapping("/health")
    public Result<HealthResponse> health() {
        return Result.success(new HealthResponse("meridian-framework", "UP"));
    }
}
```

`application.yml`:

```yaml
spring:
  application:
    name: meridian-framework
  flyway:
    enabled: false
server:
  port: 8080
management:
  endpoints:
    web:
      exposure:
        include: health
springdoc:
  swagger-ui:
    path: /swagger-ui.html
meridian:
  web:
    cors:
      allowed-origins: ${MERIDIAN_WEB_CORS_ALLOWED_ORIGINS:}
      allow-credentials: ${MERIDIAN_WEB_CORS_ALLOW_CREDENTIALS:false}
```

`application-dev.yml`:

```yaml
spring:
  datasource:
    url: jdbc:mysql://${MYSQL_HOST:127.0.0.1}:${MYSQL_PORT:33061}/${MYSQL_DATABASE:meridian_framework}?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai
    username: ${MYSQL_USER:meridian}
    password: ${MYSQL_PASSWORD:meridian_local_password}
    driver-class-name: com.mysql.cj.jdbc.Driver
  flyway:
    enabled: true
    locations: classpath:db/migration
    community-db-support-enabled: true
meridian:
  web:
    cors:
      allowed-origins: ${MERIDIAN_WEB_CORS_ALLOWED_ORIGINS:http://localhost:5173}
      allow-credentials: ${MERIDIAN_WEB_CORS_ALLOW_CREDENTIALS:true}
logging:
  level:
    com.meridian: DEBUG
```

`application-prod.yml`:

```yaml
spring:
  datasource:
    url: ${SPRING_DATASOURCE_URL}
    username: ${SPRING_DATASOURCE_USERNAME}
    password: ${SPRING_DATASOURCE_PASSWORD}
    driver-class-name: com.mysql.cj.jdbc.Driver
  flyway:
    enabled: false
meridian:
  web:
    cors:
      allowed-origins: ${MERIDIAN_WEB_CORS_ALLOWED_ORIGINS:}
      allow-credentials: ${MERIDIAN_WEB_CORS_ALLOW_CREDENTIALS:false}
logging:
  level:
    com.meridian: INFO
```

Integration tests activate `dev`, set Testcontainers datasource properties, and explicitly set `spring.flyway.enabled=true` and `spring.flyway.community-db-support-enabled=true`.

- [ ] **Step 4: Add Testcontainers integration test**

```java
package com.meridian.server;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Testcontainers
class MeridianServerApplicationTests {
    @Container
    static MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", mysql::getJdbcUrl);
        registry.add("spring.datasource.username", mysql::getUsername);
        registry.add("spring.datasource.password", mysql::getPassword);
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void flywayCreatesCoreTables() {
        Integer count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM information_schema.tables
            WHERE table_schema = DATABASE()
              AND table_name IN ('sys_org','sys_user','sys_role','sys_menu',
                'sys_user_role','sys_role_menu','sys_config','sys_login_log',
                'sys_operation_log','sys_refresh_token')
            """, Integer.class);
        assertThat(count).isEqualTo(10);
    }
}
```

- [ ] **Step 5: Verify all backend**

Run: `cd backend && ./mvnw verify`  
Expected: `BUILD SUCCESS` and table count test passes.

- [ ] **Step 6: Commit**

```bash
git add backend/meridian-server
git commit -m "feat: assemble runnable Meridian server"
```

---

### Task 7: Vue, TypeScript, and Tailwind Base

**Files:**
- Create: `frontend/package.json`, `index.html`, `vite.config.ts`, `tsconfig.json`, `tsconfig.node.json`
- Create: `src/app/main.ts`, `src/app/App.vue`, `src/router/index.ts`, `src/stores/index.ts`
- Create: `src/styles/tokens.css`, `src/styles/tailwind.css`, `src/vite-env.d.ts`
- Create: `src/lib/result.ts`
- Test: `src/lib/result.test.ts`

**Interfaces:**
- Produces routes `/login` and `/`, strict TypeScript setup, and professional workbench tokens.

- [ ] **Step 1: Create package and config**

`frontend/package.json`:

```json
{
  "name": "meridian-web",
  "private": true,
  "version": "0.1.0",
  "type": "module",
  "scripts": {
    "dev": "vite --host 0.0.0.0 --port 5173",
    "build": "vue-tsc -b && vite build",
    "preview": "vite preview",
    "test": "vitest run",
    "typecheck": "vue-tsc --noEmit"
  },
  "dependencies": {
    "axios": "^1.7.7",
    "class-variance-authority": "^0.7.0",
    "clsx": "^2.1.1",
    "pinia": "^2.2.6",
    "tailwind-merge": "^2.5.4",
    "vue": "^3.5.13",
    "vue-router": "^4.4.5"
  },
  "devDependencies": {
    "@tailwindcss/vite": "^4.0.0",
    "@vitejs/plugin-vue": "^5.2.0",
    "@vue/test-utils": "^2.4.6",
    "jsdom": "^25.0.1",
    "tailwindcss": "^4.0.0",
    "@types/node": "^22.10.1",
    "typescript": "~5.6.3",
    "vite": "^5.4.11",
    "vitest": "^2.1.5",
    "vue-tsc": "^2.1.10"
  }
}
```

`frontend/vite.config.ts`:

```typescript
import tailwindcss from '@tailwindcss/vite';
import vue from '@vitejs/plugin-vue';
import { fileURLToPath, URL } from 'node:url';
import { defineConfig } from 'vite';

export default defineConfig({
  plugins: [vue(), tailwindcss()],
  resolve: { alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) } },
  server: { proxy: { '/api': { target: 'http://localhost:8080', changeOrigin: true } } },
  test: { environment: 'jsdom', include: ['src/**/*.test.ts'] },
});
```

`frontend/tsconfig.json`:

```json
{
  "compilerOptions": {
    "target": "ES2022",
    "module": "ESNext",
    "lib": ["ES2022", "DOM", "DOM.Iterable"],
    "strict": true,
    "moduleResolution": "Bundler",
    "resolveJsonModule": true,
    "isolatedModules": true,
    "noEmit": true,
    "jsx": "preserve",
    "noUnusedLocals": true,
    "noUnusedParameters": true,
    "baseUrl": ".",
    "paths": { "@/*": ["src/*"] }
  },
  "include": ["src/**/*.ts", "src/**/*.vue"],
  "references": [{ "path": "./tsconfig.node.json" }]
}
```

`frontend/tsconfig.node.json`:

```json
{
  "compilerOptions": {
    "composite": true,
    "skipLibCheck": true,
    "module": "ESNext",
    "moduleResolution": "Bundler",
    "strict": true,
    "noEmit": true,
    "types": ["node", "vitest/globals"]
  },
  "include": ["vite.config.ts"]
}
```

`frontend/index.html`:

```html
<!doctype html>
<html lang="zh-CN">
  <head>
    <meta charset="UTF-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1.0" />
    <title>Meridian Framework</title>
  </head>
  <body>
    <div id="app"></div>
    <script type="module" src="/src/app/main.ts"></script>
  </body>
</html>
```

- [ ] **Step 2: Create app base and styles**

`src/styles/tokens.css`:

```css
:root {
  --color-surface-base: #f6f7f9;
  --color-surface-raised: #ffffff;
  --color-surface-subtle: #f0f2f5;
  --color-text-primary: #17181c;
  --color-text-secondary: #5d6470;
  --color-text-tertiary: #8b929e;
  --color-border-default: #e2e5ea;
  --color-border-strong: #c8cdd6;
  --color-border-focus: #3f5efb;
  --color-primary: #2f4fe0;
  --color-primary-hover: #2743c1;
  --color-danger: #c93a3a;
  --radius-card: 12px;
  --radius-control: 8px;
  --shadow-card: 0 1px 2px rgba(21,24,26,.06);
}
```

`src/styles/tailwind.css`:

```css
@import "tailwindcss";
@import "./tokens.css";

@theme inline {
  --color-surface-base: var(--color-surface-base);
  --color-surface-raised: var(--color-surface-raised);
  --color-surface-subtle: var(--color-surface-subtle);
  --color-text-primary: var(--color-text-primary);
  --color-text-secondary: var(--color-text-secondary);
  --color-text-tertiary: var(--color-text-tertiary);
  --color-border-default: var(--color-border-default);
  --color-primary: var(--color-primary);
}

body {
  margin: 0;
  background: var(--color-surface-base);
  color: var(--color-text-primary);
  font-family: Inter, "PingFang SC", "Microsoft YaHei", system-ui, sans-serif;
  font-size: 14px;
  line-height: 1.5;
}
```

`src/app/main.ts`:

```typescript
import { createPinia } from 'pinia';
import { createApp } from 'vue';
import App from './App.vue';
import { createMeridianRouter } from '@/router';

const app = createApp(App);
app.use(createPinia());
app.use(createMeridianRouter());
app.mount('#app');
```

`src/app/App.vue`:

```vue
<template>
  <RouterView />
</template>
```

`src/router/index.ts`:

```typescript
import { createRouter, createWebHistory } from 'vue-router';
import AppShell from '@/layouts/AppShell.vue';
import AuthLayout from '@/layouts/AuthLayout.vue';

export function createMeridianRouter() {
  return createRouter({
    history: createWebHistory(),
    routes: [
      {
        path: '/login',
        component: AuthLayout,
        children: [{ path: '', name: 'login', component: () => import('@/modules/auth/LoginPage.vue') }],
      },
      {
        path: '/',
        component: AppShell,
        children: [{ path: '', name: 'workbench', component: () => import('@/modules/dashboard/WorkbenchPage.vue') }],
      },
    ],
  });
}
```

`src/stores/index.ts`:

```typescript
export { createPinia } from 'pinia';
```

`src/vite-env.d.ts`:

```typescript
/// <reference types="vite/client" />
```

`src/lib/result.ts`:

```typescript
export interface ApiResult<T> {
  code: string | number;
  message: string;
  data: T;
  traceId?: string | null;
}

export function unwrapResult<T>(result: ApiResult<T>): T {
  if (result.code !== 0 && result.code !== '0') {
    throw new Error(result.message || 'Request failed');
  }
  return result.data;
}
```

`src/lib/result.test.ts`:

```typescript
import { describe, expect, it } from 'vitest';
import { unwrapResult } from './result';

describe('unwrapResult', () => {
  it('returns data for successful result', () => {
    expect(unwrapResult({ code: 0, message: 'success', data: 'UP' })).toBe('UP');
  });

  it('rejects failed result', () => {
    expect(() => unwrapResult({ code: 'COMMON_0001', message: 'System error', data: null })).toThrow('System error');
  });
});
```

- [ ] **Step 3: Install and verify**

Run: `cd frontend && pnpm install && pnpm test && pnpm typecheck`  
Expected: tests pass and typecheck exits 0.

- [ ] **Step 4: Commit**

```bash
git add frontend
git commit -m "feat: add Meridian Vue application base"
```

---

### Task 8: shadcn-vue-Compatible Primitives and Layouts

**Files:**
- Create: `components.json`
- Create: `src/lib/utils.ts`
- Create UI primitives: Button, Card set, Input
- Create: `AuthLayout.vue`, `AppShell.vue`, `LoginPage.vue`, `WorkbenchPage.vue`
- Test: `src/components/ui/button/Button.test.ts`

**Interfaces:**
- Produces `Button`, `Card`, `CardHeader`, `CardTitle`, `CardContent`, `Input`, and base layouts.

- [ ] **Step 1: Write failing Button test**

```typescript
import { mount } from '@vue/test-utils';
import { describe, expect, it } from 'vitest';
import Button from './Button.vue';

describe('Button', () => {
  it('renders primary variant', () => {
    const wrapper = mount(Button, { props: { type: 'submit' }, slots: { default: 'Sign in' } });
    expect(wrapper.text()).toBe('Sign in');
    expect(wrapper.classes()).toContain('bg-primary');
    expect(wrapper.attributes('type')).toBe('submit');
  });
});
```

- [ ] **Step 2: Verify failure**

Run: `cd frontend && pnpm test -- src/components/ui/button/Button.test.ts`  
Expected: file not found.

- [ ] **Step 3: Implement utilities and primitives**

`components.json`:

```json
{
  "$schema": "https://shadcn-vue.com/schema.json",
  "style": "new-york",
  "typescript": true,
  "tailwind": { "config": "", "css": "src/styles/tailwind.css", "baseColor": "neutral", "cssVariables": true },
  "framework": "vite",
  "aliases": { "components": "@/components", "utils": "@/lib/utils", "ui": "@/components/ui" }
}
```

`src/lib/utils.ts`:

```typescript
import { clsx, type ClassValue } from 'clsx';
import { twMerge } from 'tailwind-merge';

export function cn(...inputs: ClassValue[]) {
  return twMerge(clsx(inputs));
}
```

`Button.vue`:

```vue
<script setup lang="ts">
import { cva } from 'class-variance-authority';
import { computed } from 'vue';
import { cn } from '@/lib/utils';

const variants = cva(
  'inline-flex h-9 items-center justify-center rounded-[var(--radius-control)] px-4 text-sm font-medium transition-colors disabled:opacity-50 focus-visible:ring-2 focus-visible:ring-[var(--color-border-focus)] focus-visible:outline-none',
  {
    variants: {
      variant: {
        primary: 'bg-primary text-white hover:bg-[var(--color-primary-hover)]',
        outline: 'border border-border-default bg-surface-raised hover:bg-surface-subtle',
        ghost: 'hover:bg-surface-subtle',
      },
    },
    defaultVariants: { variant: 'primary' },
  },
);

const props = withDefaults(defineProps<{ type?: 'button' | 'submit' | 'reset'; variant?: 'primary' | 'outline' | 'ghost' }>(), {
  type: 'button',
  variant: 'primary',
});

const classes = computed(() => cn(variants({ variant: props.variant })));
</script>

<template>
  <button :type="type" :class="classes"><slot /></button>
</template>
```

Create index exports for each primitive.

`Card.vue`:

```vue
<script setup lang="ts">
import { cn } from '@/lib/utils';
const props = defineProps<{ class?: string }>();
</script>
<template>
  <section :class="cn('rounded-[var(--radius-card)] border border-border-default bg-surface-raised shadow-[var(--shadow-card)]', props.class)">
    <slot />
  </section>
</template>
```

`CardHeader.vue`:

```vue
<script setup lang="ts">
import { cn } from '@/lib/utils';
const props = defineProps<{ class?: string }>();
</script>

<template>
  <header :class="cn('flex items-start justify-between gap-4 p-5 pb-0', props.class)">
    <slot />
  </header>
</template>
```

`CardTitle.vue`:

```vue
<script setup lang="ts">
import { cn } from '@/lib/utils';
const props = defineProps<{ class?: string }>();
</script>

<template>
  <h2 :class="cn('text-base font-semibold tracking-tight', props.class)">
    <slot />
  </h2>
</template>
```

`CardContent.vue`:

```vue
<script setup lang="ts">
import { cn } from '@/lib/utils';
const props = defineProps<{ class?: string }>();
</script>

<template>
  <div :class="cn('p-5', props.class)">
    <slot />
  </div>
</template>
```

`src/components/ui/card/index.ts`:

```typescript
export { default as Card } from './Card.vue';
export { default as CardContent } from './CardContent.vue';
export { default as CardHeader } from './CardHeader.vue';
export { default as CardTitle } from './CardTitle.vue';
```

`Input.vue`:

```vue
<script setup lang="ts">
import { cn } from '@/lib/utils';

withDefaults(defineProps<{ modelValue?: string; type?: string; placeholder?: string; required?: boolean }>(), {
  modelValue: '',
  type: 'text',
  placeholder: '',
  required: false,
});

defineEmits<{ 'update:modelValue': [value: string] }>();
</script>

<template>
  <input
    :value="modelValue"
    :type="type"
    :placeholder="placeholder"
    :required="required"
    :class="cn('h-9 w-full rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-3 outline-none focus:ring-2 focus:ring-[var(--color-border-focus)]')"
    @input="$emit('update:modelValue', ($event.target as HTMLInputElement).value)"
  />
</template>
```

- [ ] **Step 4: Create layouts and pages**

`AuthLayout.vue`:

```vue
<template>
  <main class="flex min-h-screen items-center justify-center bg-surface-base px-4">
    <div class="w-full max-w-sm">
      <p class="text-sm font-medium text-primary">Meridian Framework</p>
      <h1 class="mt-2 mb-7 text-xl font-semibold tracking-tight">企业工作台</h1>
      <RouterView />
    </div>
  </main>
</template>
```

`LoginPage.vue`:

```vue
<script setup lang="ts">
import { reactive } from 'vue';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';

const form = reactive({ username: '', password: '' });
</script>

<template>
  <Card>
    <CardHeader><CardTitle>登录</CardTitle></CardHeader>
    <CardContent>
      <form class="space-y-4" @submit.prevent>
        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">用户名</span>
          <Input v-model="form.username" required placeholder="请输入用户名" />
        </label>
        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">密码</span>
          <Input v-model="form.password" required type="password" placeholder="请输入密码" />
        </label>
        <Button type="submit" class="w-full">登录</Button>
      </form>
    </CardContent>
  </Card>
</template>
```

`AppShell.vue`:

```vue
<template>
  <div class="flex min-h-screen bg-surface-base">
    <aside class="hidden w-64 shrink-0 border-r border-border-default bg-surface-raised p-4 md:block">
      <p class="text-sm font-semibold">Meridian</p>
      <nav class="mt-6 space-y-1 text-sm">
        <RouterLink to="/" class="block rounded-[var(--radius-control)] bg-surface-subtle px-3 py-2 font-medium">工作台</RouterLink>
      </nav>
    </aside>
    <div class="flex min-w-0 flex-1 flex-col">
      <header class="flex h-14 items-center justify-between border-b border-border-default bg-surface-raised px-5">
        <span class="text-sm font-medium">企业工作台</span>
        <span class="text-xs text-text-tertiary">Milestone 1</span>
      </header>
      <main class="flex-1 p-6"><RouterView /></main>
    </div>
  </div>
</template>
```

`WorkbenchPage.vue`:

```vue
<script setup lang="ts">
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
</script>

<template>
  <div class="mx-auto max-w-6xl">
    <div>
      <h1 class="text-xl font-semibold tracking-tight">今日概览</h1>
      <p class="mt-1 text-sm text-text-secondary">Meridian 工程骨架已准备完成，可进入后续认证与权限里程碑。</p>
    </div>

    <div class="mt-5 grid gap-4 md:grid-cols-3">
      <Card>
        <CardHeader><CardTitle>后端服务</CardTitle></CardHeader>
        <CardContent>
          <p class="text-2xl font-semibold">Spring Boot 4</p>
          <p class="mt-1 text-sm text-text-secondary">Maven 多模块</p>
        </CardContent>
      </Card>

      <Card>
        <CardHeader><CardTitle>前端工程</CardTitle></CardHeader>
        <CardContent>
          <p class="text-2xl font-semibold">Vue 3</p>
          <p class="mt-1 text-sm text-text-secondary">专业工作台风格</p>
        </CardContent>
      </Card>

      <Card>
        <CardHeader><CardTitle>数据层</CardTitle></CardHeader>
        <CardContent>
          <p class="text-2xl font-semibold">MySQL 8</p>
          <p class="mt-1 text-sm text-text-secondary">Flyway 迁移</p>
        </CardContent>
      </Card>
    </div>
  </div>
</template>
```

- [ ] **Step 5: Verify**

Run: `cd frontend && pnpm test && pnpm typecheck && pnpm build`  
Expected: all pass.

- [ ] **Step 6: Commit**

```bash
git add frontend
git commit -m "feat: add Meridian workbench design primitives"
```

---

### Task 9: Frontend Health API Integration

**Files:**
- Create: `src/api/types.ts`
- Create: `src/api/http.ts`
- Create: `src/api/health.ts`
- Modify: `src/modules/dashboard/WorkbenchPage.vue`
- Test: `src/api/health.test.ts`

**Interfaces:**
- Produces `getHealth(): Promise<HealthResponse>` and workbench service status card.

- [ ] **Step 1: Write failing test**

```typescript
import { describe, expect, it, vi } from 'vitest';
import { getHealth } from './health';
import { http } from './http';

vi.mock('./http', () => ({ http: { get: vi.fn() } }));

describe('getHealth', () => {
  it('requests and unwraps health response', async () => {
    vi.mocked(http.get).mockResolvedValue({
      data: { code: 0, message: 'success', data: { service: 'meridian-framework', status: 'UP' } },
    });
    await expect(getHealth()).resolves.toEqual({ service: 'meridian-framework', status: 'UP' });
    expect(http.get).toHaveBeenCalledWith('/health');
  });
});
```

- [ ] **Step 2: Verify failure**

Run: `cd frontend && pnpm test -- src/api/health.test.ts`  
Expected: module not found.

- [ ] **Step 3: Implement API files**

`src/api/types.ts`:

```typescript
export interface HealthResponse {
  service: string;
  status: string;
}

export interface ApiResult<T> {
  code: string | number;
  message: string;
  data: T;
  traceId?: string | null;
}
```

`src/api/http.ts`:

```typescript
import axios from 'axios';

export const http = axios.create({
  baseURL: '/api',
  timeout: 10000,
  headers: { 'Content-Type': 'application/json' },
});
```

`src/api/health.ts`:

```typescript
import { unwrapResult } from '@/lib/result';
import { http } from './http';
import type { ApiResult, HealthResponse } from './types';

export async function getHealth(): Promise<HealthResponse> {
  const response = await http.get<ApiResult<HealthResponse>>('/health');
  return unwrapResult(response.data);
}
```

- [ ] **Step 4: Update workbench**

Replace the Workbench script and page content with:

```vue
<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { getHealth } from '@/api/health';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';

const serviceStatus = ref('检测中');
const serviceError = ref<string | null>(null);

onMounted(async () => {
  try {
    serviceStatus.value = (await getHealth()).status;
  } catch {
    serviceStatus.value = '不可用';
    serviceError.value = '后端服务暂时无法访问';
  }
});
</script>

<template>
  <div class="mx-auto max-w-7xl">
    <div>
      <h1 class="text-xl font-semibold tracking-tight">今日概览</h1>
      <p class="mt-1 text-sm text-text-secondary">Meridian 工程骨架已准备完成，可进入后续认证与权限里程碑。</p>
    </div>

    <div class="mt-5 grid gap-4 md:grid-cols-4">
      <Card>
        <CardHeader><CardTitle>后端服务</CardTitle></CardHeader>
        <CardContent>
          <p class="text-2xl font-semibold">Spring Boot 4</p>
          <p class="mt-1 text-sm text-text-secondary">Maven 多模块</p>
        </CardContent>
      </Card>

      <Card>
        <CardHeader><CardTitle>前端工程</CardTitle></CardHeader>
        <CardContent>
          <p class="text-2xl font-semibold">Vue 3</p>
          <p class="mt-1 text-sm text-text-secondary">专业工作台风格</p>
        </CardContent>
      </Card>

      <Card>
        <CardHeader><CardTitle>数据层</CardTitle></CardHeader>
        <CardContent>
          <p class="text-2xl font-semibold">MySQL 8</p>
          <p class="mt-1 text-sm text-text-secondary">Flyway 迁移</p>
        </CardContent>
      </Card>

      <Card>
        <CardHeader><CardTitle>服务状态</CardTitle></CardHeader>
        <CardContent>
          <p class="text-2xl font-semibold">{{ serviceStatus }}</p>
          <p v-if="serviceError" class="mt-1 text-sm text-[var(--color-danger)]">{{ serviceError }}</p>
          <p v-else class="mt-1 text-sm text-text-secondary">/api/health</p>
        </CardContent>
      </Card>
    </div>
  </div>
</template>
```

- [ ] **Step 5: Verify**

Run: `cd frontend && pnpm test && pnpm typecheck && pnpm build`  
Expected: all pass.

- [ ] **Step 6: Commit**

```bash
git add frontend/src/api frontend/src/modules/dashboard/WorkbenchPage.vue
git commit -m "feat: connect Meridian workbench to health API"
```

---

### Task 10: CI and Full Verification

**Files:**
- Create: `.github/workflows/ci.yml`
- Modify: `README.md`

**Interfaces:**
- Produces backend verify and frontend test/typecheck/build jobs.

- [ ] **Step 1: Create workflow**

```yaml
name: CI
on:
  push:
    branches: [master, main]
  pull_request:
jobs:
  backend:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: "17"
          cache: maven
      - name: Verify
        working-directory: backend
        run: ./mvnw verify
  frontend:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: pnpm/action-setup@v4
        with:
          version: 9.9.0
      - uses: actions/setup-node@v4
        with:
          node-version: "22"
          cache: pnpm
          cache-dependency-path: frontend/pnpm-lock.yaml
      - name: Install
        working-directory: frontend
        run: pnpm install --frozen-lockfile
      - name: Test
        working-directory: frontend
        run: pnpm test
      - name: Typecheck
        working-directory: frontend
        run: pnpm typecheck
      - name: Build
        working-directory: frontend
        run: pnpm build
```

- [ ] **Step 2: Document CI**

Append to `README.md`:

```markdown
## CI

GitHub Actions executes backend Maven verification, frontend Vitest, TypeScript typecheck, and production build.
```

- [ ] **Step 3: Run full verification**

```bash
docker compose up --wait mysql
cd backend && ./mvnw verify
cd ../frontend && pnpm install --frozen-lockfile && pnpm test && pnpm typecheck && pnpm build
cd .. && git diff --check
```

Expected: backend and frontend verification succeed; `git diff --check` has no output.

- [ ] **Step 4: Commit**

```bash
git add .github/workflows/ci.yml README.md
git commit -m "ci: verify Meridian project skeleton"
```

---

## Milestone 1 Acceptance Checklist

- [ ] Repository is named `meridian-framework`.
- [ ] `make db-up` starts MySQL 8.
- [ ] `cd backend && ./mvnw verify` succeeds.
- [ ] Flyway creates all ten `sys_*` tables.
- [ ] `meridian-server` starts with the `dev` profile.
- [ ] `GET /actuator/health` works.
- [ ] `GET /api/health` returns `Result<HealthResponse>`.
- [ ] OpenAPI UI is available.
- [ ] Frontend tests, typecheck, and build pass.
- [ ] Workbench calls `/api/health` through Vite proxy.
- [ ] Professional workbench tokens, layouts, and shadcn-vue-compatible primitives exist.
- [ ] CI verifies backend and frontend.
- [ ] Final Git working tree is clean.

## Self-Review Result

- This plan deliberately covers Milestone 1 only. Authentication, RBAC, security implementation, complete system pages, and deployment hardening belong to later milestone plans.
- It covers the spec's Milestone 1 scope: Monorepo, Maven modules, MySQL, Flyway, backend startup, Vue/Tailwind/shadcn-vue setup, proxy, OpenAPI, CI, and local documentation.
- Naming consistently uses `meridian-framework`, `meridian-server`, `meridian-web`, and `com.meridian`.
- Every task has explicit files, interfaces, tests or verification, implementation guidance, and a commit.
