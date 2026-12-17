# RBAC Permission Matrix

This document is generated from Spring MVC handler mappings and Flyway-seeded RBAC data.

Regenerate it with:

```bash
./scripts/update-rbac-permission-matrix.sh
```

## API permission matrix

| Method | Path | Permission |
| --- | --- | --- |
| POST | /api/auth/login | — |
| POST | /api/auth/logout | — |
| POST | /api/auth/refresh | — |
| GET | /api/me/menus | — |
| PATCH | /api/me/password | `profile:self:change-password` |
| GET | /api/me/permissions | — |
| GET | /api/me/profile | `profile:self:view` |
| PUT | /api/me/profile | `profile:self:update` |
| GET | /api/system/configs | `system:config:list` |
| PUT | /api/system/configs | `system:config:update` |
| GET | /api/system/dicts | `system:dict:list` |
| POST | /api/system/dicts | `system:dict:create` |
| GET | /api/system/dicts/by-code/{code}/items | `system:dict:list` |
| DELETE | /api/system/dicts/{id} | `system:dict:delete` |
| PUT | /api/system/dicts/{id} | `system:dict:update` |
| GET | /api/system/dicts/{typeId}/items | `system:dict-item:list` |
| POST | /api/system/dicts/{typeId}/items | `system:dict-item:create` |
| DELETE | /api/system/dicts/{typeId}/items/{itemId} | `system:dict-item:delete` |
| PUT | /api/system/dicts/{typeId}/items/{itemId} | `system:dict-item:update` |
| GET | /api/system/login-logs | `system:login-log:list` |
| GET | /api/system/menus | `system:menu:list` |
| POST | /api/system/menus | `system:menu:create` |
| DELETE | /api/system/menus/{id} | `system:menu:delete` |
| PUT | /api/system/menus/{id} | `system:menu:update` |
| GET | /api/system/operation-logs | `system:operation-log:list` |
| GET | /api/system/orgs | `system:org:list` |
| POST | /api/system/orgs | `system:org:create` |
| DELETE | /api/system/orgs/{id} | `system:org:delete` |
| PUT | /api/system/orgs/{id} | `system:org:update` |
| GET | /api/system/roles | `system:role:list` |
| POST | /api/system/roles | `system:role:create` |
| DELETE | /api/system/roles/{id} | `system:role:delete` |
| PUT | /api/system/roles/{id} | `system:role:update` |
| GET | /api/system/roles/{roleId}/menus | `system:role:assign-menu` |
| PUT | /api/system/roles/{roleId}/menus | `system:role:assign-menu` |
| GET | /api/system/users | `system:user:list` |
| POST | /api/system/users | `system:user:create` |
| DELETE | /api/system/users/{id} | `system:user:delete` |
| GET | /api/system/users/{id} | `system:user:list` |
| PUT | /api/system/users/{id} | `system:user:update` |
| PATCH | /api/system/users/{id}/password | `system:user:reset-password` |
| PATCH | /api/system/users/{id}/status | `system:user:update` |
| GET | /api/system/users/{userId}/roles | `system:user:assign-role` |
| PUT | /api/system/users/{userId}/roles | `system:user:assign-role` |

## Built-in role permission matrix

### USER

- `profile:self:view`

### SYSTEM_ADMIN

- `profile:self:update`
- `profile:self:view`
- `system:config:list`
- `system:config:update`
- `system:dict-item:create`
- `system:dict-item:delete`
- `system:dict-item:list`
- `system:dict-item:update`
- `system:dict:create`
- `system:dict:delete`
- `system:dict:list`
- `system:dict:update`
- `system:login-log:list`
- `system:menu:create`
- `system:menu:delete`
- `system:menu:list`
- `system:menu:update`
- `system:operation-log:list`
- `system:org:create`
- `system:org:delete`
- `system:org:list`
- `system:org:update`
- `system:role:assign-menu`
- `system:role:create`
- `system:role:delete`
- `system:role:list`
- `system:role:update`
- `system:user:assign-role`
- `system:user:create`
- `system:user:delete`
- `system:user:list`
- `system:user:reset-password`
- `system:user:update`

### SUPER_ADMIN

- `profile:self:change-password`
- `profile:self:update`
- `profile:self:view`
- `system:config:list`
- `system:config:update`
- `system:dict-item:create`
- `system:dict-item:delete`
- `system:dict-item:list`
- `system:dict-item:update`
- `system:dict:create`
- `system:dict:delete`
- `system:dict:list`
- `system:dict:update`
- `system:login-log:list`
- `system:menu:create`
- `system:menu:delete`
- `system:menu:list`
- `system:menu:update`
- `system:operation-log:list`
- `system:org:create`
- `system:org:delete`
- `system:org:list`
- `system:org:update`
- `system:role:assign-menu`
- `system:role:create`
- `system:role:delete`
- `system:role:list`
- `system:role:update`
- `system:user:assign-role`
- `system:user:create`
- `system:user:delete`
- `system:user:list`
- `system:user:reset-password`
- `system:user:update`

## Token snapshot semantics

Access tokens embed the role and permission authorities that were current at login or refresh. Role and permission changes take effect after refresh or access-token expiry.
