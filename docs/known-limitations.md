# Data Permission Known Limitations and Risk Register

This register records the risks closed by the data-permission hardening work and the limitations that remain by design. It is intended for maintainers who are deciding whether Meridian's current permission model is safe for a business scenario or needs a follow-up phase.

- **Status date:** 2026-12-06
- **Feature documentation:** [Data permissions](data-permissions.md)
- **Risk owner:** Meridian maintainers
- **Review trigger:** Adding a scoped API, introducing tenant or field-level requirements, observing scope-resolution performance issues, or accepting a `CUSTOM_ORG` requirement

Do not infer implementation from the future-work entries below. An item is implemented only when its data model, API, mapper predicates, guards, and tests exist together.

## Risks fixed on this branch

| ID | Status | Risk | Resolution and evidence |
| --- | --- | --- | --- |
| `DP-FIX-001` | Closed | Updating a role without `dataScope` reset its persisted scope to `SELF`, which could unintentionally narrow the role's access. | An omitted or `null` update value now preserves the persisted scope. Create still defaults to `SELF`, an explicit update replaces the value, and an invalid value remains a validation error. `SystemRoleAdminServiceTest.updatePreservesOmittedDataScope` and related role tests cover the contract. |
| `DP-FIX-002` | Closed | `ORG_AND_CHILDREN` path predicates passed `%` and `_` through as SQL `LIKE` wildcards. With `ESCAPE '\|'`, `\|` is now the escape character and must be doubled to remain literal. | User, organization, login-log, and operation-log path predicates escape `\|`, `%`, and `_` and use `ESCAPE '\|'`. H2 mapper/service tests cover each wildcard character for the supported path filters. |
| `DP-FIX-003` | Closed | The no-current-organization error contract had no integration coverage. | `DataPermissionsIntegrationTests` uses a real login flow plus a MockMvc request through the Spring MVC layer against MySQL Testcontainers/Flyway. It asserts HTTP `400`, `COMMON_0002`, and the exact message `Current user has no organization`. |
| `DP-FIX-004` | Closed | Login-log filtering had no direct sibling-organization boundary fixture. | `SystemLoginLogServiceTest` includes `/root-other/`, a sibling user, and a sibling login row. `ORG_AND_CHILDREN` returns current and descendant rows and excludes the sibling row. |

## Current design boundaries

These are accepted limitations, not latent partially implemented features.

| ID | Status | Boundary and impact | Current control or follow-up |
| --- | --- | --- | --- |
| `DP-BOUND-001` | Accepted | No `CUSTOM_ORG`: a role cannot select an arbitrary set of organizations. | Use the closest built-in scope. If business requirements require custom sets, use the future extension entry below rather than treating the absence as a defect. |
| `DP-BOUND-002` | Accepted | No `sys_role_data_org`: there is no role-to-organization association table. | Do not assume a custom organization allowlist exists. Adding it requires schema, API, resolver, filters, guards, and tests as one phase. |
| `DP-BOUND-003` | Accepted | No field-level permissions: row visibility does not hide individual response fields. | RBAC controls whether an operation may be called. APIs and UI must not rely on this model for field masking; design a separate field-level permission phase if needed. |
| `DP-BOUND-004` | Accepted | No multi-tenant isolation: organizations are authorization boundaries, not tenants. | A deployment and its database represent one logical application population. If tenant isolation is required, provide deployment, database, or another explicit isolation boundary before relying on organization paths. |
| `DP-BOUND-005` | Accepted | No data-scope cache: services resolve the effective scope for each supported request. | This favors correctness over query work. Monitor scope-resolution query cost; introduce caching only with invalidation tests and evidence that the cost is material. |
| `DP-BOUND-006` | Accepted | No hidden SQL interceptor or automatic global row filtering. | Every supported read or mutation must add explicit mapper filters or service guards plus tests. New modules must not assume that data permissions are inherited automatically. |
| `DP-BOUND-007` | Accepted | Database restore is manual. | Application rollback is image-only and requires `MERIDIAN_CONFIRM_SCHEMA_COMPATIBLE=true`. If a migration is not backward compatible, the operator must choose a forward fix or explicitly restore a pre-migration backup. |

## CI and release status

| ID | Status | Observation | Current control or follow-up |
| --- | --- | --- | --- |
| `DP-OPS-001` | Current | GitHub Actions CI exists in `.github/workflows/ci.yml` and runs backend Maven verification, frontend lint/test/typecheck/build, Docker Compose validation, release contract tests, real MySQL/Flyway integration, and backend/frontend image builds. | Keep the workflow synchronized with the full local verification sequence and project tool versions. |
| `DP-OPS-002` | Closed | CD/release automation was incomplete. | Tag-driven release workflow, immutable digest deployment, image/source preflight, first-run bootstrap, migration validation/migration scripts, real MySQL integration coverage, deployment health checks, explicit application rollback acknowledgement, and release documentation now exist. First real tag and target-server execution remain the operational acceptance steps. |

## Business-scenario uncertainty

| ID | Status | Uncertainty | Current control or follow-up |
| --- | --- | --- | --- |
| `DP-UNC-001` | Open | The current scope model covers representative system-management scenarios. It has not been validated against a complete catalog of real business organization structures, custom-access expectations, field-sensitive workflows, or tenant isolation requirements. | Do not infer these requirements from the current implementation. Gather concrete business scenarios and acceptance criteria before designing `CUSTOM_ORG`, field permissions, caching, or tenant isolation. |

## Future `CUSTOM_ORG` extension

`CUSTOM_ORG` remains a future feature. A complete extension would need all of the following:

1. A new enum and database scope mapping.
2. A migration for `sys_role_data_org` and seed behavior.
3. Role APIs and UI that validate and manage the selected organization set.
4. Effective-context resolution that combines custom sets without unexpectedly narrowing a broader built-in scope.
5. Explicit mapper predicates for selected organizations.
6. Explicit mutation guards for targets and destinations.
7. Unit, H2/MySQL integration, and HTTP contract tests for every supported API.

Until that phase exists, `CUSTOM_ORG` is neither an API value, database value, frontend option, nor reserved implemented scope.

## Optional direct-MySQL compatibility follow-up

The dedicated wildcard tests for `%`, `_`, and `|` currently run with H2. Full backend verification also runs MySQL Testcontainers integration tests, but there is no dedicated direct-MySQL test that exercises all three escaped characters across every path predicate.

A targeted Testcontainers MySQL test is optional follow-up work if the supported MySQL version matrix changes or if maintainers want database-engine-specific proof for each mapper. It is not required to use the current implementation.
