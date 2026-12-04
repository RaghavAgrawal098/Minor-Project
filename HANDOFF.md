# KYRO — interim handoff (snapshot)

Branch `feat/redesign-proctoring`, commit `669dad7`. This zip is the last green commit; Phase 3 is in progress and not included.

## Done
- **Phase 0**: baseline builds/tests, repo junk removed, `/healthz` kept, CLAUDE.md added.
- **Phase 1**: Thymeleaf removed, JSON-only API with typed record DTOs, package by feature, `open-in-view: false`, N+1 fixed, sessions in Postgres (spring-session-jdbc, Flyway V6), actuator health only, springdoc (dev only), JSON logs with request id, pagination, Testcontainers on Postgres 16.
- **Phase 2**: invite-code registration, teacher approval, email verification, password reset, profile + session management, login lockout, optional TOTP (flag off), institution settings, admin APIs, no demo seeds (Flyway V7). Frontend register page now asks for an invite code.

## Verified
- `mvn -B clean verify`: 69 tests, 0 failures, 0 errors (Postgres 16 via Testcontainers).
- Frontend: `npm run build` OK, `npx vitest run` 22 passed.

## Not yet done
- Phase 3 (exam engine v2: question types, question bank, shuffle, scoring strategies, reset/regrade/invalidate, imports/exports, analytics, notifications, ICS, QR).
- Env table in README/.env.example, render.yaml, CSP headers, dependency audit, final HANDOFF.

## Assumptions so far
- Lockout returns a generic 429; the rate limiter is in-memory (single Render instance).
- Bare local exam times without an offset are treated as UTC.
- New institutions are onboarded by an existing admin.
- Rotating SECRET_KEY invalidates stored TOTP secrets.
