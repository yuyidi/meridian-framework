# Meridian Global Dictionary Management

This document describes the Meridian global dictionary system: dictionary types, dictionary items, permissions, management UI, and the reusable selector API.

## Global scope

A dictionary type is a global enumerable value, such as `user-status`. Dictionary items belong to a dictionary type and represent the selectable values, such as `ACTIVE` and `PENDING`.

The feature is global by design:

- Dictionary data is not owned by an organization, tenant, user, or business module.
- Any future module may reference the same global dictionary code.
- Dictionary codes are unique among non-deleted types.
- Item values are unique among non-deleted items within their type.
- The system does not create private dictionaries or module-specific copies.

The global scope makes the feature suitable for stable enumerable values shared across Meridian modules. It is not a general key-value configuration store; runtime configuration remains in system configuration management.

## Data model

The schema is introduced by `backend/meridian-server/src/main/resources/db/migration/V6__init_global_dictionary.sql`.

### `sys_dict_type`

| Column | Type | Rules |
| --- | --- | --- |
| `id` | `BIGINT` | Primary key, assigned ID |
| `code` | `VARCHAR(64)` | Required, unique among live rows |
| `name` | `VARCHAR(64)` | Required |
| `status` | `TINYINT` | `1` enabled, `0` disabled |
| `remark` | `VARCHAR(255)` | Nullable |
| `created_by` | `BIGINT` | Nullable |
| `created_at` | `DATETIME` | Required |
| `updated_by` | `BIGINT` | Nullable |
| `updated_at` | `DATETIME` | Nullable |
| `deleted` | `TINYINT` | `0` live, `1` logically deleted |
| `delete_token` | `BIGINT` | `0` for live rows, row ID after deletion |

Indexes and constraints:

```text
UNIQUE (code, delete_token)
INDEX idx_sys_dict_type_name(name)
```

### `sys_dict_item`

| Column | Type | Rules |
| --- | --- | --- |
| `id` | `BIGINT` | Primary key, assigned ID |
| `type_id` | `BIGINT` | Required, references `sys_dict_type(id)` |
| `label` | `VARCHAR(64)` | Required display label |
| `value` | `VARCHAR(64)` | Required stored value |
| `sort` | `INT` | Required, default `0` |
| `status` | `TINYINT` | `1` enabled, `0` disabled |
| `remark` | `VARCHAR(255)` | Nullable |
| `created_by` | `BIGINT` | Nullable |
| `created_at` | `DATETIME` | Required |
| `updated_by` | `BIGINT` | Nullable |
| `updated_at` | `DATETIME` | Nullable |
| `deleted` | `TINYINT` | `0` live, `1` logically deleted |
| `delete_token` | `BIGINT` | `0` for live rows, row ID after deletion |

Indexes and constraints:

```text
UNIQUE (type_id, value, delete_token)
INDEX idx_sys_dict_item_type_sort(type_id, sort)
FOREIGN KEY (type_id) REFERENCES sys_dict_type(id)
```

`delete_token` implements logical-delete uniqueness on MySQL. Live rows use `0`; deletion sets it to the row's own ID. Therefore a deleted dictionary code or deleted item value can be reused by a new live row without violating the unique key. Deletion never physically removes dictionary data.

## API contracts

All dictionary APIs use the unified `Result` envelope:

```json
{
  "code": 0,
  "message": "success",
  "data": {},
  "traceId": null
}
```

Successful operations return numeric `code` `0`. Validation failures use `COMMON_0002`; missing live rows use `COMMON_0404`. All IDs crossing API boundaries are strings.

### Dictionary types

```text
GET    /api/system/dicts
POST   /api/system/dicts
PUT    /api/system/dicts/{id}
DELETE /api/system/dicts/{id}
```

#### List types

Query parameters:

```text
page=1
size=20
keyword=gender
status=1
```

Response data:

```json
{
  "records": [
    {
      "id": "1",
      "code": "gender",
      "name": "Gender",
      "status": 1,
      "remark": "Global gender options",
      "itemCount": 3,
      "createdAt": "2026-11-25T10:00:00"
    }
  ],
  "total": 1,
  "page": 1,
  "size": 20
}
```

Rules:

- `keyword` matches code or name.
- `status` accepts `0`, `1`, or null for all statuses.
- Default page is `1`; invalid pages are normalized to `1`.
- Default size is `20`; invalid sizes are normalized to `20` and the maximum size is `200`.
- Results are ordered by `id DESC`.
- `itemCount` counts live items only and is retrieved with the page query rather than one query per row.

#### Create and update types

Create and update requests use the same shape:

```json
{
  "code": "gender",
  "name": "Gender",
  "status": 1,
  "remark": "Global gender options"
}
```

Validation:

- `code` is required and matches `^[a-z][a-z0-9-]{1,63}$`.
- `code` is unique among non-deleted types.
- `name` is required and at most 64 characters.
- `status` is required and must be `0` or `1`.
- `remark` is optional and at most 255 characters.

Update rules:

- The type identified by `{id}` must exist and not be logically deleted.
- A type can be re-enabled by setting `status` to `1`.
- Updating a type does not change its items.
- Audit fields `updated_by` and `updated_at` are populated from the current authenticated user.

#### Delete a type

Deletion is logical and transactional:

- The type must exist and not already be logically deleted.
- The parent row is locked with `SELECT ... FOR UPDATE` before children are tombstoned.
- All live child items are logically deleted in the same transaction.
- The lock serializes deletion with item create and update transactions, so no live child can be inserted or updated after the parent is logically deleted.
- Audit fields are updated on the type and its live items.
- Future module dependencies may block deletion; this phase has no dependency table.

### Dictionary items

```text
GET    /api/system/dicts/{typeId}/items
POST   /api/system/dicts/{typeId}/items
PUT    /api/system/dicts/{typeId}/items/{itemId}
DELETE /api/system/dicts/{typeId}/items/{itemId}
```

#### List items

Query parameters and paging behavior match dictionary types. `keyword` matches item label or value. Optional `status` filters by `0` or `1`. Results are ordered by `sort ASC, id ASC`.

Response record:

```json
{
  "id": "10",
  "typeId": "1",
  "label": "Active",
  "value": "ACTIVE",
  "sort": 1,
  "status": 1,
  "remark": null
}
```

#### Create and update items

Create and update requests use the same shape:

```json
{
  "label": "Active",
  "value": "ACTIVE",
  "sort": 1,
  "status": 1,
  "remark": null
}
```

Validation:

- `label` is required and at most 64 characters.
- `value` is required, matches `^[A-Za-z0-9_-]{1,64}$`, and is unique among non-deleted items in the same type.
- `sort` is a required integer.
- `status` is required and must be `0` or `1`.
- `remark` is optional and at most 255 characters.
- The parent type must exist, not be logically deleted, and be enabled for create and update.
- The parent is locked and revalidated inside the same transaction as item create and update.
- An update must target a non-deleted item that belongs to `{typeId}`.
- Item status can be changed with the normal update API.

#### Delete an item

Deletion is logical, requires the item to belong to the specified live type, and has no enabled-status precondition. Audit fields are updated when the item is tombstoned.

### Selector options

```text
GET /api/system/dicts/by-code/{code}/items
```

Response data:

```json
[
  {
    "id": "10",
    "label": "Active",
    "value": "ACTIVE",
    "sort": 1
  },
  {
    "id": "12",
    "label": "Pending",
    "value": "PENDING",
    "sort": 3
  }
]
```

Rules:

- The dictionary code must identify an existing, non-deleted, enabled type.
- Only enabled, non-deleted items are returned.
- Options are ordered by `sort ASC, id ASC`.
- Unknown or disabled codes return `COMMON_0002`.
- This is a reusable selector API for authenticated callers, not an anonymous public API.

## Permissions

Migration V6 seeds the `/system/dicts` menu, action records, and assignments for `SUPER_ADMIN` and `SYSTEM_ADMIN`.

| Operation | Required permission |
| --- | --- |
| List dictionary types and selector options | `system:dict:list` |
| Create dictionary type | `system:dict:create` |
| Update dictionary type | `system:dict:update` |
| Delete dictionary type | `system:dict:delete` |
| List dictionary items | `system:dict-item:list` |
| Create dictionary item | `system:dict-item:create` |
| Update dictionary item | `system:dict-item:update` |
| Delete dictionary item | `system:dict-item:delete` |

Every backend route uses Spring Security `@PreAuthorize` with the exact `PERMISSION_*` authority. Frontend route and button checks only improve the interface; backend enforcement is the security boundary. Ordinary users without the required permission receive the unified `AUTH_1003` error with HTTP `403`.

All mutating controller methods are annotated with `@OperationLog(module = "字典管理", ...)`. The operation-log aspect records the operation, method, path, request parameters, response code, and error message as described in [profile-and-logs.md](profile-and-logs.md).

## Frontend management behavior

The management page is:

```text
frontend/src/modules/system/DictManagementPage.vue
```

The dynamic authorization route is `/system/dicts`, mapped from menu component key `system/dicts/index`. The route requires `system:dict:list`. Meridian never loads executable Vue source from the backend; the component key resolves only to the locally compiled component map.

The page provides two related lists:

1. Dictionary types on the left, with code, name, live item count, and status.
2. Items of the selected type on the right, with label, value, sort, and status.

Shared behavior:

- Type and item tables support keyword search, status filtering, pagination, loading, empty, and inline error states.
- Selecting a type loads its items and resets the item filters.
- The selected type is displayed with its name and code.
- Type and item forms use the shared `FormDrawer`.
- Deleting a type or item uses `ConfirmDialog`; type deletion explicitly warns that its items will also be deleted.
- Successful create, update, and delete operations show toast feedback.
- API and validation errors render inline and never use browser alerts.
- Request generation counters ignore stale list responses when the user switches types or queries.
- Mutating actions are hidden when the current user lacks the corresponding action permission.

The type form validates code and name before submitting. The item form validates label, the `^[A-Za-z0-9_-]{1,64}$` value pattern, and integer sort. Backend validation remains authoritative.

After a type is deleted, the page clears the selected item list if that type was selected. After an item is deleted, the item list refreshes.

## Reusing `DictSelect`

The reusable selector component is:

```text
frontend/src/components/business/DictSelect.vue
```

Props:

| Prop | Type | Default | Behavior |
| --- | --- | --- | --- |
| `code` | `string` | required | Dictionary type code to load |
| `modelValue` | `string \| null` | required | Selected item value |
| `placeholder` | `string` | `请选择` | Placeholder text |
| `disabled` | `boolean` | `false` | Disables the select |

The component supports `v-model`. On mount and whenever `code` changes it calls `loadDictOptions(code)`, renders enabled options in backend order, and emits `update:modelValue` with the selected item value. Selecting the placeholder emits `null` rather than an empty string. A request-generation guard ignores stale responses from a previous dictionary code.

Example:

```vue
<script setup lang="ts">
import { ref } from 'vue';
import DictSelect from '@/components/business/DictSelect.vue';

const status = ref<string | null>(null);
</script>

<template>
  <DictSelect
    v-model="status"
    code="user-status"
    placeholder="Select status"
  />
</template>
```

The component renders loading and disabled states and an inline error when the selector API fails. It does not cache options. Future forms can use it without duplicating option loading or API permission behavior.

The typed frontend API clients are in:

```text
frontend/src/api/system/dict.ts
frontend/src/api/system/types.ts
```

## Testing and verification

Backend coverage:

- `SystemDictTypeServiceTest` covers type mapping, CRUD, duplicate codes, pagination, status validation, path-ID parsing, controller routes, permissions, operation-log annotations, and transactional child deletion.
- `SystemDictItemServiceTest` covers item mapping, CRUD, duplicate values, parent validation, audit fields, pagination, and controller contracts.
- `GlobalDictionaryIntegrationTests` runs against MySQL through Flyway and Testcontainers. It verifies V6 migration, `SUPER_ADMIN` and `SYSTEM_ADMIN` access, ordinary-user `403`, unified response fields, CRUD, duplicate rejection, selector ordering, enabled-only options, concurrent parent-deletion/child-mutation serialization, and logical deletion with reusable codes and values.

Frontend coverage:

- `frontend/src/api/system/dict.test.ts` verifies paths, HTTP methods, query parameters, bodies, and result unwrapping.
- `frontend/src/modules/system/DictManagementPage.test.ts` verifies rendering, search, pagination, selection, CRUD flows, confirmation, inline errors, permission-gated actions, stale-response handling, and design-system component use.
- `frontend/src/components/business/DictSelect.test.ts` verifies option loading and order, model updates, loading and error states, and disabled behavior.
- `frontend/src/router/guards.test.ts` verifies the `system/dicts/index` component mapping and the `/system/dicts` known authorization route.

Run the full verification suite from the repository root:

```bash
docker compose config --quiet
cd backend && ./mvnw verify
cd ../frontend && pnpm lint && pnpm test && pnpm typecheck && pnpm build
cd .. && git diff --check
git status --short
```

Expected results:

- Docker Compose configuration is valid.
- Maven verification, including unit and integration tests, passes.
- Frontend lint, unit tests, type checking, and production build pass.
- `git diff --check` reports no whitespace errors.
- After committing, `git status --short` produces no output.

## Future extensions

Potential future milestones include:

- A dictionary cache for high-frequency reads, with explicit invalidation on mutation.
- Import and export for dictionary definitions.
- Version history or audit trails beyond the operation log.
- Business-private dictionaries.
- Multi-tenant dictionaries.
- Internationalized labels.
- Dependency tracking that blocks deleting a type or value still referenced by live business data.
- Dictionary-driven database constraints.

These extensions are not part of the current phase. API and data-model changes should preserve the global-scope and backend-permission boundaries documented above.
