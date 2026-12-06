# Meridian Data Permission Risk Hardening Design

## Background

Meridian’s first data-permission phase is complete, but review identified four risk areas that should be fixed before they become operational problems:

1. Role updates can accidentally downgrade a role’s existing data scope.
2. Organization path filtering uses unescaped SQL `LIKE` patterns.
3. The no-current-organization error contract is not covered by a real HTTP integration test.
4. Login-log filtering lacks a direct sibling-organization boundary fixture.

## Goals

- Make role updates preserve an omitted `dataScope`.
- Escape SQL wildcard characters in organization-path filters.
- Add end-to-end coverage for `COMMON_0002` when an organization-based scope has no current organization.
- Add login-log coverage for a sibling organization path.
- Record known limitations and follow-up work in formal documentation.

## Non-goals

- No `CUSTOM_ORG`.
- No `sys_role_data_org`.
- No field-level permissions.
- No multi-tenant isolation.
- No data-permission caching.
- No hidden SQL interceptor.
- No CD pipeline work.
- No integration-test restructuring beyond the new cases.

## Decisions

### Role update semantics

- Role create with omitted `dataScope` defaults to `SELF`.
- Role update with omitted `dataScope` preserves the persisted value.
- Role update with an explicit `dataScope` updates it.
- Invalid `dataScope` remains a validation error.

### Organization-path SQL

All `ORG_AND_CHILDREN` path predicates must treat `%`, `_`, and `|` as literal characters. Use an explicit `ESCAPE '|'` pattern with nested `REPLACE` expressions.

### Error contract

An organization-based scope with no current organization must return:

```text
COMMON_0002
HTTP 400
Current user has no organization
```

### Login-log boundary

Login-log tests must include a sibling organization such as `/root-other/` and prove it is excluded from `ORG_AND_CHILDREN`.
