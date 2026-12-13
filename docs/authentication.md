# Meridian Authentication

This document describes the Milestone 2 authentication and current-user behavior.

## Initial administrator setup

- In the `dev` profile, Meridian can bootstrap an administrator when there are no active users in `sys_user`.
- Set the username and password before first startup:

```dotenv
MERIDIAN_INITIAL_ADMIN_USERNAME=admin
MERIDIAN_INITIAL_ADMIN_PASSWORD=<local-strong-password>
```

- `MERIDIAN_INITIAL_ADMIN_PASSWORD` has no default. The initializer rejects blank passwords, passwords shorter than 8 characters, and passwords equal to the username.
- The initializer stores only a BCrypt password hash and assigns role `1`. It does not create or reset the administrator when any active user already exists.
- Production (`prod`) sets `meridian.security.initial-admin.enabled=false`.

## Login endpoint

`POST /api/auth/login`

Request:

```json
{"username": "admin", "password": "<password>"}
```

On success, the response contains a short-lived access token, its `expiresIn` seconds, and a user summary. The server also sets the refresh-token cookie and writes a successful login log.

Wrong username, wrong password, and unknown users return the same generic invalid-credentials error. A disabled user returns a distinct disabled-user error.

Repeated failures are throttled independently by account and client IP. The defaults allow 5 failures per account and 20 failures per IP in a 15-minute sliding window; a successful login clears that account's failure window. Throttled requests return `AUTH_1007` with HTTP `429` and are not counted again. The limits are configurable through `meridian.security.login-throttle`. Login usernames are limited to 64 characters and passwords to 72 characters. The throttle state is in-memory and per JVM; it resets on process restart and is not shared across horizontally scaled instances. Behind a proxy, the backend uses `X-Real-IP` only when the direct remote address matches the explicitly configured `meridian.security.login-throttle.trusted-proxies` list; the default is loopback only. Entries may be exact IPs or CIDR ranges.

## Authentication service decomposition

The former broad `AuthService` is split into focused backend collaborators:

| Collaborator | Responsibility |
| --- | --- |
| `LoginService` | Credential verification, throttling, token issuance, response assembly, and success/failure login logging |
| `RefreshFlowService` | Refresh confirmation, token rotation, snapshot refresh, and refresh response assembly |
| `LogoutService` | Refresh confirmation enforcement, refresh-token revocation, and cookie clearing |
| `AuthorizationSnapshotFactory` | Role, permission, and `ROLE_*` / `PERMISSION_*` authority snapshot construction |
| `AuthCookieWriter` | Refresh-cookie reading, writing, and clearing |
| `AuthConfirmationPolicy` | Shared `X-Meridian-Refresh` constants; refresh and logout each enforce the confirmation check |

The split is an internal backend implementation detail. Endpoint paths, request and response contracts, token claims, cookie attributes, and error codes are unchanged. See [backend-architecture.md](backend-architecture.md) for the full architecture guardrails.

## Access token storage and transport

- The frontend keeps the access token in memory only.
- Requests send it as `Authorization: Bearer <access-token>`.
- Never store the access token in localStorage, sessionStorage, cookies, URLs, or logs.
- A page reload clears the in-memory token; the frontend refreshes automatically through the refresh cookie.
- Refresh tokens are never returned in the JSON body and never enter URLs or logs.

## Access token lifetime

- Algorithm: HS256.
- Default TTL: `MERIDIAN_ACCESS_TOKEN_TTL_SECONDS`, default `7200` (2 hours).
- Production has no compiled-in secret default and requires `APP_SECURITY_JWT_SECRET`; the secret must contain at least 32 UTF-8 bytes.

## Refresh cookie

- Cookie name: `meridian_refresh_token`.
- Attributes: `HttpOnly`, `Secure` (defaults to `true` in production, `false` in local development), `SameSite=Strict`, and `Path=/api/auth`.
- Max age follows the refresh-token TTL, default `MERIDIAN_REFRESH_TOKEN_TTL_SECONDS=604800` (7 days).
- The database stores only the SHA-256 token hash. Refresh tokens are rotated on every successful refresh: the old token is marked revoked and linked to its replacement.

## X-Meridian-Refresh header

`POST /api/auth/refresh` and `POST /api/auth/logout` require:

```text
X-Meridian-Refresh: 1
```

This explicit confirmation is CSRF protection for the cookie-based refresh endpoints. Requests without the exact header value `1` fail with refresh confirmation required. The header must be sent by JavaScript that controls the request; it is not filled in automatically by browsers for cross-site requests.

## Logout behavior

`POST /api/auth/logout` also requires `X-Meridian-Refresh: 1`. It revokes the refresh token from the cookie, clears the cookie with a zero max age, and does not require an access token. Existing access tokens remain valid until they expire because access-token validation is stateless.

An administrative password reset revokes all of the target user's refresh tokens in the same transaction as the password update. Login uses a row-level locked user read in the same transaction as refresh-token issuance, so a concurrent old-password login cannot commit a fresh unrevoked token after the reset. Existing access tokens still follow their normal stateless expiry.

## Current user endpoints

All require a valid access token:

- `GET /api/me/profile` — id, username, nickname, and sorted role codes.
- `GET /api/me/menus` — authorized menu tree.
- `GET /api/me/permissions` — sorted permission codes.

Menu and permission authorization semantics are documented in [authorization.md](authorization.md).

The current user is resolved from the JWT subject and `authorities` claim. Meridian does not query the user table on every request; an access token remains authenticated until it expires. Business endpoints still apply their own current-state checks, such as profile lookup and authorization-aware reads.

## JWT claims

| Claim | Meaning |
| --- | --- |
| `iss` | configured JWT issuer |
| `sub` | numeric user id as a string |
| `jti` | random token id |
| `iat` / `exp` | issue and expiry times |
| `username` | username |
| `authorities` | authorization snapshot with `ROLE_*` and `PERMISSION_*` authorities |
| `token_use` | always `access`; refresh tokens are never accepted as access tokens |

## Authorization snapshot in the JWT

At login and refresh, the auth service loads role codes and permissions and writes them to the access token as `ROLE_*` and `PERMISSION_*` authorities. The bearer-token filter uses this snapshot for official Spring Security method checks. Role and permission changes therefore take effect when the user refreshes or the old access token expires.

Access tokens signed by the current configuration must contain the `authorities` claim; legacy minimal tokens are rejected instead of receiving a default role.

## Disabled-user behavior

Disabled users cannot log in and cannot refresh. Their existing access token remains valid until it expires because access-token validation is stateless. Business reads and mutations may independently filter or reject disabled users from current database state.

## Production environment variables

Required:

- `APP_SECURITY_JWT_SECRET` — HS256 secret, minimum 32 bytes, no default.
- `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`.
- `MERIDIAN_WEB_CORS_ALLOWED_ORIGINS` — explicit production origins.

Recommended controls:

- `MERIDIAN_REFRESH_COOKIE_SECURE=true` (production default).
- `MERIDIAN_WEB_CORS_ALLOW_CREDENTIALS=true` only when the cookie-refresh frontend needs it and CORS origins are exact.
- `MERIDIAN_ACCESS_TOKEN_TTL_SECONDS` and `MERIDIAN_REFRESH_TOKEN_TTL_SECONDS` may override the 2-hour and 7-day defaults.
- `MERIDIAN_LOGIN_ACCOUNT_FAILURE_LIMIT`, `MERIDIAN_LOGIN_IP_FAILURE_LIMIT`, `MERIDIAN_LOGIN_THROTTLE_WINDOW_SECONDS`, `MERIDIAN_LOGIN_THROTTLE_MAX_TRACKED_KEYS`, and `MERIDIAN_LOGIN_TRUSTED_PROXIES` may override the login-throttle defaults.

## Local testing credentials handling

- Keep local administrator and database credentials in `.env`; `.env` must not be committed.
- The dev JWT secret and database defaults are explicitly local-only values and are not production defaults.
- Use throwaway local values in integration tests and temporary environments; do not reuse production credentials.
- The production JWT secret has no fallback. Startup fails if it is missing or shorter than 32 bytes.
