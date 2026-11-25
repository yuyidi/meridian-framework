# Meridian Global Dictionary Management Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Implement global dictionary types and items with backend CRUD, a management page, a reusable selector, permissions, tests, and documentation.

**Architecture:** The feature stays inside `meridian-module-system` and reuses the existing RBAC, operation-log, pagination, and workbench component patterns. The frontend adds one dynamic route and one reusable selector. No caching, import/export, private dictionaries, or multi-tenant behavior is introduced.

**Tech Stack:** Java 17, Spring Boot 4.1.3, MyBatis-Plus 3.5.17, MySQL 8, Flyway, Vue 3, TypeScript, Tailwind CSS, Vitest, Playwright-ready component tests.

**Spec:** `docs/superpowers/specs/2026-11-25-meridian-global-dictionary-management-design.md`

## Global Constraints

- Repository/product remains Meridian Framework.
- Java base package remains `com.meridian`.
- API prefix remains `/api`.
- TypeScript remains strict.
- Success response code remains numeric `0`.
- Error codes remain stable strings.
- IDs crossing API boundaries remain strings.
- Dictionary scope is global only.
- Backend permissions remain the security boundary.
- Mutating dictionary endpoints are annotated with `@OperationLog`.
- Every task must leave `git diff --check` clean.
- Every task ends with a Git commit.
- Full backend verification is:
  ```bash
  cd backend && ./mvnw verify
  ```
- Full frontend verification is:
  ```bash
  cd frontend && pnpm lint && pnpm test && pnpm typecheck && pnpm build
  ```

---

## Task 0: V6 Dictionary Schema, Permissions, and Navigation

**Files:**
- Create: `backend/meridian-server/src/main/resources/db/migration/V6__init_global_dictionary.sql`
- Modify: `backend/meridian-server/src/test/java/com/meridian/server/RbacAuthorizationIntegrationTests.java`

**Interfaces:**
- Produces `sys_dict_type` and `sys_dict_item`.
- Produces dictionary permissions and `/system/dicts` navigation.
- Produces fixed menu IDs:
  - `118` dictionary page
  - `151` create dictionary type
  - `152` update dictionary type
  - `153` delete dictionary type
  - `154` list dictionary items
  - `155` create dictionary item
  - `156` update dictionary item
  - `157` delete dictionary item

- [ ] **Step 1: Write failing permission assertions**

Add to the expected SUPER_ADMIN permission set:

```text
system:dict:list
system:dict:create
system:dict:update
system:dict:delete
system:dict-item:list
system:dict-item:create
system:dict-item:update
system:dict-item:delete
```

Add navigation assertions:

```java
assertThat(childIds(findMenu(adminMenus, "100").path("children")))
        .contains("118");
assertThat(findMenu(adminMenus, "118").path("routePath").asText())
        .isEqualTo("/system/dicts");
```

- [ ] **Step 2: Run the failing integration test**

```bash
cd backend
./mvnw -pl meridian-server -am -Dtest=RbacAuthorizationIntegrationTests test
```

Expected: fail because V6 and menu `118` do not exist.

- [ ] **Step 3: Create V6 migration**

Create two tables with logical delete and a `delete_token` discriminator so deleted codes and values can be reused:

```sql
CREATE TABLE sys_dict_type (
  id BIGINT NOT NULL PRIMARY KEY,
  code VARCHAR(64) NOT NULL,
  name VARCHAR(64) NOT NULL,
  status TINYINT NOT NULL DEFAULT 1,
  remark VARCHAR(255) NULL,
  created_by BIGINT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_by BIGINT NULL,
  updated_at DATETIME NULL,
  deleted TINYINT NOT NULL DEFAULT 0,
  delete_token BIGINT NOT NULL DEFAULT 0,
  CONSTRAINT uk_sys_dict_type_code UNIQUE(code, delete_token),
  INDEX idx_sys_dict_type_name(name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE sys_dict_item (
  id BIGINT NOT NULL PRIMARY KEY,
  type_id BIGINT NOT NULL,
  label VARCHAR(64) NOT NULL,
  value VARCHAR(64) NOT NULL,
  sort INT NOT NULL DEFAULT 0,
  status TINYINT NOT NULL DEFAULT 1,
  remark VARCHAR(255) NULL,
  created_by BIGINT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_by BIGINT NULL,
  updated_at DATETIME NULL,
  deleted TINYINT NOT NULL DEFAULT 0,
  delete_token BIGINT NOT NULL DEFAULT 0,
  CONSTRAINT uk_sys_dict_item_type_value UNIQUE(type_id, value, delete_token),
  CONSTRAINT fk_sys_dict_item_type FOREIGN KEY(type_id) REFERENCES sys_dict_type(id),
  INDEX idx_sys_dict_item_type_sort(type_id, sort)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
```

Seed page and actions under system management menu `100`, with fixed IDs `118` and `151`–`157`.

Assign all dictionary menus and actions to `SUPER_ADMIN` and `SYSTEM_ADMIN` with non-colliding `sys_role_menu` IDs.

- [ ] **Step 4: Verify migration and permissions**

```bash
cd backend
./mvnw -pl meridian-server -am -Dtest=RbacAuthorizationIntegrationTests test
```

Expected: pass.

- [ ] **Step 5: Commit**

```bash
git add backend/meridian-server
git commit -m "feat: seed Meridian global dictionary schema"
```

---

## Task 1: Dictionary Type Backend

**Files:**
- Create: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/dto/DictTypePageRequest.java`
- Create: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/dto/DictTypeResponse.java`
- Create: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/dto/DictTypeCreateRequest.java`
- Create: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/dto/DictTypeUpdateRequest.java`
- Create: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/entity/SysDictTypeEntity.java`
- Create: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/mapper/SysDictTypeMapper.java`
- Create: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/service/SystemDictTypeService.java`
- Create: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/web/DictTypeController.java`
- Create: `backend/modules/meridian-module-system/src/test/java/com/meridian/modules/system/service/SystemDictTypeServiceTest.java`

**Interfaces:**
- `pageDictTypes(DictTypePageRequest request): PageResult<DictTypeResponse>`
- `createDictType(DictTypeCreateRequest request): DictTypeResponse`
- `updateDictType(Long id, DictTypeUpdateRequest request): DictTypeResponse`
- `deleteDictType(Long id): void`

- [ ] **Step 1: Write failing service tests**

Cover:

```text
1. page maps IDs and dates
2. keyword filters code or name
3. create stores code/name/status/audit
4. update changes mutable fields
5. duplicate live code returns COMMON_0002
6. missing active type returns COMMON_0404
7. delete is logical and cascades to items
8. page size is capped at 200
```

Representative test:

```java
@Test
void createRejectsDuplicateLiveCode() {
    when(dictTypeMapper.countDuplicateCode("gender", null)).thenReturn(1L);

    assertThatThrownBy(() -> service.createDictType(
            new DictTypeCreateRequest("gender", "性别", 1, null)
    )).isInstanceOfSatisfying(BusinessException.class, exception -> {
        assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
        assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0002");
    });
}
```

- [ ] **Step 2: Run failing tests**

```bash
cd backend
./mvnw -pl modules/meridian-module-system -Dtest=SystemDictTypeServiceTest test
```

Expected: compile failure because classes do not exist.

- [ ] **Step 3: Implement DTOs, entity, mapper, service, controller**

Controller:

```java
@GetMapping("/dicts")
@RequirePermission("system:dict:list")
public Result<PageResult<DictTypeResponse>> page(DictTypePageRequest request)

@PostMapping("/dicts")
@RequirePermission("system:dict:create")
@OperationLog(module = "字典管理", action = "创建字典")
public Result<DictTypeResponse> create(@Valid @RequestBody DictTypeCreateRequest request)

@PutMapping("/dicts/{id}")
@RequirePermission("system:dict:update")
@OperationLog(module = "字典管理", action = "更新字典")
public Result<DictTypeResponse> update(@PathVariable Long id, @Valid @RequestBody DictTypeUpdateRequest request)

@DeleteMapping("/dicts/{id}")
@RequirePermission("system:dict:delete")
@OperationLog(module = "字典管理", action = "删除字典")
public Result<Void> delete(@PathVariable Long id)
```

Rules:

- `code` pattern is `^[a-z][a-z0-9-]{1,63}$`.
- `name` is required.
- `status` accepts `0` or `1`.
- Deletion sets `deleted=1`, `delete_token=id`, and updates all child items in one transaction.
- List ordering is `id DESC`.
- List response includes `itemCount`.

- [ ] **Step 4: Verify**

```bash
cd backend
./mvnw -pl modules/meridian-module-system -Dtest=SystemDictTypeServiceTest test
```

Expected: pass.

- [ ] **Step 5: Commit**

```bash
git add backend/modules/meridian-module-system
git commit -m "feat: add Meridian dictionary type API"
```

---

## Task 2: Dictionary Item Backend

**Files:**
- Create: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/dto/DictItemPageRequest.java`
- Create: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/dto/DictItemResponse.java`
- Create: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/dto/DictItemCreateRequest.java`
- Create: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/dto/DictItemUpdateRequest.java`
- Create: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/entity/SysDictItemEntity.java`
- Create: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/mapper/SysDictItemMapper.java`
- Create: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/service/SystemDictItemService.java`
- Create: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/web/DictItemController.java`
- Create: `backend/modules/meridian-module-system/src/test/java/com/meridian/modules/system/service/SystemDictItemServiceTest.java`

**Interfaces:**
- `pageDictItems(Long typeId, DictItemPageRequest request): PageResult<DictItemResponse>`
- `createDictItem(Long typeId, DictItemCreateRequest request): DictItemResponse`
- `updateDictItem(Long typeId, Long itemId, DictItemUpdateRequest request): DictItemResponse`
- `deleteDictItem(Long typeId, Long itemId): void`

- [ ] **Step 1: Write failing service tests**

Cover:

```text
1. page maps IDs and sorting
2. keyword filters label or value
3. create stores label/value/sort/status/audit
4. update changes mutable fields
5. duplicate live value in same type returns COMMON_0002
6. missing parent type returns COMMON_0404
7. missing item returns COMMON_0404
8. disabled parent rejects create and update
9. page size is capped at 200
```

Representative test:

```java
@Test
void createRejectsDuplicateLiveValueInsideSameDictionary() {
    when(dictTypeMapper.selectActiveById(1L)).thenReturn(activeType);
    when(dictItemMapper.countDuplicateValue(1L, "MALE", null)).thenReturn(1L);

    assertThatThrownBy(() -> service.createDictItem(
            1L,
            new DictItemCreateRequest("男", "MALE", 1, 1, null)
    )).isInstanceOfSatisfying(BusinessException.class, exception ->
            assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0002"));
}
```

- [ ] **Step 2: Run failing tests**

```bash
cd backend
./mvnw -pl modules/meridian-module-system -Dtest=SystemDictItemServiceTest test
```

Expected: compile failure because classes do not exist.

- [ ] **Step 3: Implement item DTOs, entity, mapper, service, controller**

Controller:

```java
@GetMapping("/dicts/{typeId}/items")
@RequirePermission("system:dict-item:list")
public Result<PageResult<DictItemResponse>> page(
        @PathVariable Long typeId,
        DictItemPageRequest request)

@PostMapping("/dicts/{typeId}/items")
@RequirePermission("system:dict-item:create")
@OperationLog(module = "字典管理", action = "创建字典项")
public Result<DictItemResponse> create(
        @PathVariable Long typeId,
        @Valid @RequestBody DictItemCreateRequest request)

@PutMapping("/dicts/{typeId}/items/{itemId}")
@RequirePermission("system:dict-item:update")
@OperationLog(module = "字典管理", action = "更新字典项")
public Result<DictItemResponse> update(
        @PathVariable Long typeId,
        @PathVariable Long itemId,
        @Valid @RequestBody DictItemUpdateRequest request)

@DeleteMapping("/dicts/{typeId}/items/{itemId}")
@RequirePermission("system:dict-item:delete")
@OperationLog(module = "字典管理", action = "删除字典项")
public Result<Void> delete(
        @PathVariable Long typeId,
        @PathVariable Long itemId)
```

Rules:

- `value` pattern is `^[A-Za-z0-9_-]{1,64}$`.
- Item must belong to the specified type.
- Parent type must be active for create/update.
- Item ordering is `sort ASC, id ASC`.
- Deletion sets `deleted=1`, `delete_token=id`.

- [ ] **Step 4: Verify**

```bash
cd backend
./mvnw -pl modules/meridian-module-system -Dtest=SystemDictItemServiceTest test
```

Expected: pass.

- [ ] **Step 5: Commit**

```bash
git add backend/modules/meridian-module-system
git commit -m "feat: add Meridian dictionary item API"
```

---

## Task 3: Dictionary Option Selector API

**Files:**
- Create: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/dto/DictItemOptionResponse.java`
- Modify: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/web/DictTypeController.java`
- Modify: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/service/SystemDictTypeService.java`
- Modify: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/mapper/SysDictItemMapper.java`
- Modify: `backend/modules/meridian-module-system/src/test/java/com/meridian/modules/system/service/SystemDictTypeServiceTest.java`

**Interfaces:**
- `loadOptionsByCode(String code): List<DictItemOptionResponse>`

- [ ] **Step 1: Write failing tests**

Cover:

```text
1. returns enabled items from an enabled dictionary
2. orders by sort and id
3. excludes disabled items
4. unknown code returns COMMON_0002
5. disabled dictionary returns COMMON_0002
```

Representative test:

```java
@Test
void loadOptionsByCodeReturnsOnlyEnabledOptions() {
    when(dictTypeMapper.selectActiveByCode("gender")).thenReturn(activeType);
    when(dictItemMapper.selectEnabledOptions(1L)).thenReturn(List.of(
            item(1L, "男", "MALE", 1),
            item(2L, "女", "FEMALE", 2)
    ));

    assertThat(service.loadOptionsByCode("gender")).containsExactly(
            new DictItemOptionResponse("1", "男", "MALE", 1),
            new DictItemOptionResponse("2", "女", "FEMALE", 2)
    );
}
```

- [ ] **Step 2: Run failing tests**

```bash
cd backend
./mvnw -pl modules/meridian-module-system -Dtest=SystemDictTypeServiceTest test
```

Expected: fail because `loadOptionsByCode` does not exist.

- [ ] **Step 3: Implement the selector endpoint**

Controller:

```java
@GetMapping("/dicts/by-code/{code}/items")
@RequirePermission("system:dict:list")
public Result<List<DictItemOptionResponse>> options(@PathVariable String code)
```

- [ ] **Step 4: Verify**

```bash
cd backend
./mvnw -pl modules/meridian-module-system -Dtest=SystemDictTypeServiceTest test
```

Expected: pass.

- [ ] **Step 5: Commit**

```bash
git add backend/modules/meridian-module-system
git commit -m "feat: add Meridian dictionary option API"
```

---

## Task 4: Dictionary Backend Integration Tests

**Files:**
- Create: `backend/meridian-server/src/test/java/com/meridian/server/GlobalDictionaryIntegrationTests.java`

**Interfaces:**
- Consumes MySQL/Flyway and all dictionary APIs.

- [ ] **Step 1: Write integration scenarios**

Cover:

```text
1. unauthorized dictionary APIs return 403
2. dictionary type list is empty initially
3. create dictionary type
4. duplicate dictionary type code returns COMMON_0002
5. update dictionary type
6. create dictionary items
7. duplicate item value returns COMMON_0002
8. item list is sorted
9. by-code selector returns enabled options
10. disabled item is excluded
11. delete dictionary type logically deletes items
12. all successful responses use exact Result fields
```

- [ ] **Step 2: Run integration tests**

```bash
cd backend
./mvnw -pl meridian-server -am -Dtest=GlobalDictionaryIntegrationTests test
```

Expected: pass.

- [ ] **Step 3: Run full backend verification**

```bash
cd backend
./mvnw verify
```

Expected: pass.

- [ ] **Step 4: Commit**

```bash
git add backend/meridian-server
git commit -m "test: verify Meridian global dictionary APIs"
```

---

## Task 5: Frontend Dictionary API Clients and Types

**Files:**
- Modify: `frontend/src/api/system/types.ts`
- Create: `frontend/src/api/system/dict.test.ts`
- Create: `frontend/src/api/system/dict.ts`

**Interfaces:**
- `loadDictTypes(request): Promise<PageResult<DictTypeResponse>>`
- `createDictType(request): Promise<DictTypeResponse>`
- `updateDictType(id, request): Promise<DictTypeResponse>`
- `deleteDictType(id): Promise<void>`
- `loadDictItems(typeId, request): Promise<PageResult<DictItemResponse>>`
- `createDictItem(typeId, request): Promise<DictItemResponse>`
- `updateDictItem(typeId, itemId, request): Promise<DictItemResponse>`
- `deleteDictItem(typeId, itemId): Promise<void>`
- `loadDictOptions(code): Promise<DictItemOptionResponse[]>`

- [ ] **Step 1: Write failing API tests**

Assert paths, methods, request bodies, query parameters, and unwrapped responses.

Representative test:

```ts
it('creates a dictionary type', async () => {
  vi.mocked(http.post).mockResolvedValue({
    data: { code: 0, message: 'success', data: type },
  });

  await expect(createDictType(request)).resolves.toEqual(type);
  expect(http.post).toHaveBeenCalledWith('/system/dicts', request);
});
```

- [ ] **Step 2: Run failing tests**

```bash
cd frontend
pnpm test -- src/api/system/dict.test.ts
```

Expected: fail because `dict.ts` does not exist.

- [ ] **Step 3: Implement types and clients**

Use the existing system API client pattern and strict TypeScript types.

- [ ] **Step 4: Verify**

```bash
cd frontend
pnpm test -- src/api/system/dict.test.ts
pnpm typecheck
```

Expected: pass.

- [ ] **Step 5: Commit**

```bash
git add frontend/src/api/system
git commit -m "feat: add Meridian dictionary API clients"
```

---

## Task 6: Reusable Dictionary Select Component

**Files:**
- Create: `frontend/src/components/business/DictSelect.test.ts`
- Create: `frontend/src/components/business/DictSelect.vue`

**Interfaces:**
- Props:
  - `code: string`
  - `modelValue: string | null`
  - `placeholder?: string`
  - `disabled?: boolean`
- Emits:
  - `update:modelValue`

- [ ] **Step 1: Write failing component tests**

Cover:

```text
1. loads options by dictionary code
2. renders options sorted by the API
3. emits update:modelValue on change
4. shows loading state
5. shows inline API error
6. respects disabled state
```

- [ ] **Step 2: Run failing tests**

```bash
cd frontend
pnpm test -- src/components/business/DictSelect.test.ts
```

Expected: fail because the component does not exist.

- [ ] **Step 3: Implement the selector**

Use the existing design tokens and input/select styles. Do not create a new visual language.

- [ ] **Step 4: Verify**

```bash
cd frontend
pnpm test -- src/components/business/DictSelect.test.ts
pnpm typecheck
```

Expected: pass.

- [ ] **Step 5: Commit**

```bash
git add frontend/src/components/business
git commit -m "feat: add Meridian dictionary selector"
```

---

## Task 7: Dictionary Management Page

**Files:**
- Create: `frontend/src/modules/system/DictManagementPage.test.ts`
- Create: `frontend/src/modules/system/DictManagementPage.vue`

**Interfaces:**
- Uses `PageHeader`, `DataToolbar`, `DataTable`, `PaginationBar`, `StatusBadge`, `FormDrawer`, `ConfirmDialog`, `StateMessage`, and toast feedback.
- Manages dictionary types and their items.

- [ ] **Step 1: Write failing page tests**

Cover:

```text
1. renders dictionary type list
2. search updates type request
3. creates dictionary type
4. updates dictionary type
5. deletes dictionary type after confirmation
6. selects a type and loads items
7. creates dictionary item
8. updates dictionary item
9. deletes dictionary item after confirmation
10. duplicate API errors render inline
11. view-only user cannot see mutating actions
12. page uses the design-system components
```

- [ ] **Step 2: Run failing tests**

```bash
cd frontend
pnpm test -- src/modules/system/DictManagementPage.test.ts
```

Expected: fail because the page does not exist.

- [ ] **Step 3: Implement the page**

Page structure:

```text
Dictionary types table
  - code
  - name
  - item count
  - status
  - actions

Selected dictionary items table
  - label
  - value
  - sort
  - status
  - actions
```

Use one page with two sections. Do not create nested routes.

- [ ] **Step 4: Verify**

```bash
cd frontend
pnpm test -- src/modules/system/DictManagementPage.test.ts
pnpm typecheck
```

Expected: pass.

- [ ] **Step 5: Commit**

```bash
git add frontend/src/modules/system
git commit -m "feat: add Meridian dictionary management page"
```

---

## Task 8: Dynamic Route Integration

**Files:**
- Modify: `frontend/src/router/route-components.ts`
- Modify: `frontend/src/router/guards.test.ts`

**Interfaces:**
- Adds mapping:
  - `system/dicts/index` → `DictManagementPage`
- Adds path:
  - `/system/dicts`

- [ ] **Step 1: Write failing route tests**

Assert the component mapping and known route path.

- [ ] **Step 2: Run failing tests**

```bash
cd frontend
pnpm test -- src/router/guards.test.ts
```

Expected: fail because the dictionary mapping is absent.

- [ ] **Step 3: Implement route mapping**

Add the page import, component map entry, and known route path.

- [ ] **Step 4: Verify**

```bash
cd frontend
pnpm test -- src/router/guards.test.ts
pnpm typecheck
```

Expected: pass.

- [ ] **Step 5: Commit**

```bash
git add frontend/src/router
git commit -m "feat: connect Meridian dictionary route"
```

---

## Task 9: Documentation and Full Verification

**Files:**
- Create: `docs/global-dictionary.md`
- Modify: `README.md`
- Modify: `docs/system-management.md`

**Interfaces:**
- Produces final documentation and green verification.

- [ ] **Step 1: Write documentation**

Cover:

```text
global scope
data model
API contracts
permissions
frontend management behavior
DictSelect reuse
testing and verification
future extensions
```

- [ ] **Step 2: Run full verification**

```bash
docker compose config --quiet
cd backend && ./mvnw verify
cd ../frontend && pnpm lint && pnpm test && pnpm typecheck && pnpm build
cd .. && git diff --check
git status --short
```

Expected: all commands pass and the Git tree is clean.

- [ ] **Step 3: Commit**

```bash
git add README.md docs
git commit -m "docs: document Meridian global dictionary"
```

---

## Acceptance Checklist

- [ ] V6 schema and permissions are seeded.
- [ ] Dictionary type CRUD works.
- [ ] Dictionary item CRUD works.
- [ ] By-code selector API works.
- [ ] Backend permissions are enforced.
- [ ] Mutating endpoints write operation logs.
- [ ] Frontend API clients are typed and tested.
- [ ] Reusable `DictSelect` works.
- [ ] Dictionary management page works.
- [ ] `/system/dicts` dynamic route works.
- [ ] Full backend verification passes.
- [ ] Full frontend verification passes.
- [ ] Documentation is complete.
- [ ] Git tree is clean.

## Self-Review Result

- The plan stays within the approved global-dictionary scope.
- It reuses the existing system module and workbench design system.
- Logical-delete uniqueness is implemented with `delete_token`.
- No caching, import/export, private dictionaries, or multi-tenant behavior is included.
- Every task is independently testable and ends with a commit.
