# Meridian Global Dictionary Management Design

- Date: 2026-11-25
- Status: approved for implementation planning
- Scope: Milestone 7 generic capability, phase 1

## 1. Goal

Meridian needs a reusable global dictionary system for stable enumerable values used by the platform and future business modules. This phase delivers global dictionary types and items, their management APIs, a management page, and a reusable frontend dictionary selector.

The dictionary system is global. It does not model private dictionaries owned by an organization, tenant, user, or business module.

## 2. Non-goals

This phase does not implement:

- Business-private dictionaries
- Multi-tenant dictionaries
- Dictionary caching
- Dictionary import or export
- Dictionary version history
- Internationalized dictionary labels
- Dictionary-driven database constraints
- Automatically converting existing hard-coded statuses to dictionaries

Existing user, role, menu, organization, configuration, and logging behavior remains unchanged.

## 3. Users and permissions

The feature is intended for `SUPER_ADMIN` and `SYSTEM_ADMIN`.

Required permissions:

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

Frontend permission checks only improve the interface. Backend annotations and integration tests remain the security boundary.

## 4. Data model

Create two logical-delete tables.

### 4.1 `sys_dict_type`

| Column | Type | Rules |
| --- | --- | --- |
| `id` | `BIGINT` | Primary key, assigned ID |
| `code` | `VARCHAR(64)` | Required, globally unique among non-deleted rows |
| `name` | `VARCHAR(64)` | Required |
| `status` | `TINYINT` | `1` enabled, `0` disabled |
| `remark` | `VARCHAR(255)` | Nullable |
| `created_by` | `BIGINT` | Nullable |
| `created_at` | `DATETIME` | Required |
| `updated_by` | `BIGINT` | Nullable |
| `updated_at` | `DATETIME` | Nullable |
| `deleted` | `TINYINT` | `0` active, `1` deleted |

Indexes:

```text
UNIQUE uk_sys_dict_type_code(code)
INDEX idx_sys_dict_type_name(name)
```

### 4.2 `sys_dict_item`

| Column | Type | Rules |
| --- | --- | --- |
| `id` | `BIGINT` | Primary key, assigned ID |
| `type_id` | `BIGINT` | Required, references `sys_dict_type(id)` |
| `label` | `VARCHAR(64)` | Required |
| `value` | `VARCHAR(64)` | Required |
| `sort` | `INT` | Required, default `0` |
| `status` | `TINYINT` | `1` enabled, `0` disabled |
| `remark` | `VARCHAR(255)` | Nullable |
| `created_by` | `BIGINT` | Nullable |
| `created_at` | `DATETIME` | Required |
| `updated_by` | `BIGINT` | Nullable |
| `updated_at` | `DATETIME` | Nullable |
| `deleted` | `TINYINT` | `0` active, `1` deleted |

Indexes:

```text
UNIQUE uk_sys_dict_item_type_value(type_id, value)
INDEX idx_sys_dict_item_type_sort(type_id, sort)
```

The unique key must apply only to non-deleted rows. The implementation must use a deletion discriminator in the unique key or an equivalent MySQL-compatible mechanism so that a deleted value can be reused safely.

## 5. API contracts

All APIs use the existing unified `Result` contract. Successful `code` is numeric `0`. IDs crossing API boundaries are strings.

### 5.1 Dictionary types

```text
GET    /api/system/dicts
POST   /api/system/dicts
PUT    /api/system/dicts/{id}
DELETE /api/system/dicts/{id}
```

#### List

Permission:

```text
system:dict:list
```

Query:

```text
page=1
size=20
keyword=gender
status=1
```

Response:

```json
{
  "records": [
    {
      "id": "1",
      "code": "gender",
      "name": "性别",
      "status": 1,
      "remark": "Global gender dictionary",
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
- Maximum page size is 200.
- Default page is 1.
- Default size is 20.
- Order is `id DESC`.

#### Create

Permission:

```text
system:dict:create
```

Request:

```json
{
  "code": "gender",
  "name": "性别",
  "status": 1,
  "remark": "Global gender dictionary"
}
```

Rules:

- `code` uses `^[a-z][a-z0-9-]{1,63}$`.
- `code` is unique among non-deleted rows.
- `name` is required.
- `status` accepts `0` or `1`.

#### Update

Permission:

```text
system:dict:update
```

Request:

```json
{
  "code": "gender",
  "name": "性别",
  "status": 1,
  "remark": "Updated dictionary"
}
```

Rules:

- Existing dictionary must be active.
- Code can be changed but remains globally unique.
- Updating a dictionary does not change its items.

#### Delete

Permission:

```text
system:dict:delete
```

Rules:

- Logical delete.
- All child items are logically deleted in the same transaction.
- Deleting a dictionary is blocked when another live module dependency is introduced in a future milestone. This phase has no such dependency table.

### 5.2 Dictionary items

```text
GET    /api/system/dicts/{id}/items
POST   /api/system/dicts/{id}/items
PUT    /api/system/dicts/{id}/items/{itemId}
DELETE /api/system/dicts/{id}/items/{itemId}
```

#### List

Permission:

```text
system:dict-item:list
```

Query:

```text
page=1
size=20
keyword=gender
status=1
```

Response:

```json
{
  "records": [
    {
      "id": "1",
      "typeId": "1",
      "label": "男",
      "value": "MALE",
      "sort": 1,
      "status": 1,
      "remark": null
    }
  ],
  "total": 1,
  "page": 1,
  "size": 20
}
```

Rules:

- `keyword` matches label or value.
- Maximum page size is 200.
- Order is `sort ASC, id ASC`.

#### Create

Permission:

```text
system:dict-item:create
```

Request:

```json
{
  "label": "男",
  "value": "MALE",
  "sort": 1,
  "status": 1,
  "remark": null
}
```

Rules:

- Parent dictionary must exist and be active.
- `value` uses `^[A-Za-z0-9_-]{1,64}$`.
- `value` is unique among non-deleted items in the same dictionary.
- `sort` is an integer.

#### Update

Permission:

```text
system:dict-item:update
```

Request uses the same shape as create.

Rules:

- Item must belong to the specified dictionary.
- Item and parent dictionary must be active.
- Value remains unique inside the parent dictionary.

#### Delete

Permission:

```text
system:dict-item:delete
```

Rules:

- Logical delete.
- Deleting an item does not require a status precondition.

### 5.3 Public selection API

```text
GET /api/system/dicts/by-code/{code}/items
```

Permission:

```text
system:dict:list
```

Response:

```json
[
  {
    "id": "1",
    "label": "男",
    "value": "MALE",
    "sort": 1
  }
]
```

Rules:

- Returns only enabled items from the enabled dictionary.
- Ordered by `sort ASC, id ASC`.
- Unknown dictionary code returns `COMMON_0002`.

This endpoint is still backend-permission protected. It is a reusable selector API, not an anonymous public API.

## 6. Backend design

Implementation stays in `meridian-module-system`:

```text
dto/
  DictTypePageRequest.java
  DictTypeResponse.java
  DictTypeCreateRequest.java
  DictTypeUpdateRequest.java
  DictItemPageRequest.java
  DictItemResponse.java
  DictItemCreateRequest.java
  DictItemUpdateRequest.java
  DictItemOptionResponse.java
entity/
  SysDictTypeEntity.java
  SysDictItemEntity.java
mapper/
  SysDictTypeMapper.java
  SysDictItemMapper.java
service/
  SystemDictTypeService.java
  SystemDictItemService.java
web/
  DictTypeController.java
  DictItemController.java
```

Service behavior:

- Use `@Transactional`.
- Create/update/delete operations populate audit columns.
- Deletion is logical.
- Duplicate code/value validation is enforced before database writes.
- `COMMON_0002` is used for validation failures.
- `COMMON_0404` is used for missing active rows.
- Page query uses parameterized SQL.
- The list query includes item count without N+1 query behavior.

## 7. Frontend design

### 7.1 API client

Create:

```text
frontend/src/api/system/dict.ts
```

Functions:

```text
loadDictTypes(request)
createDictType(request)
updateDictType(id, request)
deleteDictType(id)
loadDictItems(typeId, request)
createDictItem(typeId, request)
updateDictItem(typeId, itemId, request)
deleteDictItem(typeId, itemId)
loadDictOptions(code)
```

### 7.2 Management page

Create:

```text
frontend/src/modules/system/DictManagementPage.vue
```

Route:

```text
/system/dicts
```

Behavior:

- Left or top dictionary type list.
- Selected dictionary shows its items.
- Type and item forms use the shared drawer system.
- Delete uses `ConfirmDialog`.
- API errors render inline.
- Loading, empty, and error states use `StateMessage`.
- Success feedback uses toast.
- Type list supports search, status, and pagination.
- Item list supports search, status, and pagination.
- Item order is visible and editable through update.

### 7.3 Reusable selector

Create:

```text
frontend/src/components/business/DictSelect.vue
```

Props:

```text
code: string
modelValue: string | null
placeholder?: string
disabled?: boolean
```

Behavior:

- Loads options with `loadDictOptions(code)`.
- Emits `update:modelValue`.
- Renders loading and error states.
- Can be reused by future forms.

## 8. Navigation and migration

A new migration seeds:

- `/system/dicts` page under system management
- Dictionary type and item action permissions
- `SUPER_ADMIN` access
- `SYSTEM_ADMIN` access

The page is added to the frontend dynamic route allowlist.

## 9. Testing

### 9.1 Backend unit tests

Cover:

- Type list mapping
- Type create/update/delete
- Type duplicate code rejection
- Item list mapping
- Item create/update/delete
- Duplicate item value rejection
- Parent dictionary status validation
- By-code option mapping
- Pagination and size cap
- Transactional child deletion

### 9.2 Backend integration tests

Cover with MySQL/Flyway:

- Migration creates tables and permissions
- SUPER_ADMIN can manage dictionaries
- SYSTEM_ADMIN can manage dictionaries
- USER receives 403
- Successful responses use the exact `Result` fields
- Type deletion removes items logically
- By-code endpoint returns enabled options only

### 9.3 Frontend tests

Cover:

- API client paths, methods, bodies, and unwrapping
- Management page rendering and permission behavior
- Type and item CRUD flows
- Drawer and confirmation behavior
- Selector loading, options, and error state
- Dynamic route mapping

## 10. Acceptance criteria

- Global dictionary types can be managed.
- Global dictionary items can be managed.
- A reusable by-code selector API exists.
- A reusable frontend dictionary selector exists.
- Permissions are enforced by the backend.
- Existing system behavior remains unchanged.
- Full backend and frontend verification pass.
- Documentation describes the API, UI, and reuse model.

## 11. Future extensions

Future milestones may add:

- Dictionary cache
- Import/export
- Version history
- Business-private dictionaries
- Multi-tenant dictionaries
- Internationalized labels
- Dependency blocking
