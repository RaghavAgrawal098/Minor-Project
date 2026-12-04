# CLAUDE.md — KYRO

Online examination + proctoring platform. Monorepo:
- `backend/`  Spring Boot 3.3 / Java 21 / JPA / Flyway / Spring Security (session cookie + CSRF). Deployed on Render (Docker).
- `frontend/` React 18 + TypeScript + Vite. Deployed on Vercel; `/api/*` is rewritten to Render by `frontend/vercel.json`.
- DB: Supabase Postgres via the **session pooler (port 5432)**. Never the transaction pooler (6543): it breaks Flyway advisory locks.

## Commands
- Backend: `cd backend && mvn -B clean verify` (tests + JaCoCo). Run: `mvn spring-boot:run` with `DATABASE_URL` set.
- Frontend: `cd frontend && npm ci && npm run build && npm test`.

## Conventions
- Flyway migrations are append-only. Never edit an applied migration (V1–V5 are frozen).
- Secrets come only from env. Only `.env.example` files are committed.
- Conventional commits on branch `feat/redesign-proctoring`.

(Expanded at the end of Phase 1–3; see the sections below once present.)
