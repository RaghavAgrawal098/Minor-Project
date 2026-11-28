# HANDOFF — what is done / what is pending

## Verified (in sandbox)
- Flyway V1..V5 SQL run clean on real PostgreSQL 16 (RLS on, DEFERRABLE order swap works).
- Frontend (OLD pages, before rewrite) passed `tsc`, `vite build`, vitest.
- NOT verified: Java compile / `mvn verify` (Maven Central blocked in sandbox). javac syntax-only parse is clean.

## Already changed in this zip
- Python/Flask leftovers removed. Monorepo layout: backend/, frontend/, render.yaml.
- application.yml: `open-in-view: true` (API controllers touch LAZY relations -> was LazyInitializationException), thymeleaf cache on.
- NEW `ApiExceptionHandler` (JSON {"error": "..."} for /api: ResponseStatusException, validation, bad body, conflict).
- REWRITTEN `ApiAuthController`: `GET /api/auth/csrf` -> {token}, register now logs user in (session), rate limit uses `RateLimitFilter.getClientIp`, safe changeSessionId.
- Dockerfile (JVM flags, skips test compile), render.yaml (root, dockerContext ./backend), .env.example (session pooler 5432).

## Frontend — done
- All frontend items from the earlier handoff implemented. `npm ci && npm run build && npm test` pass (21 tests).
- Browser smoke test passed against a MOCKED API only; never run against the real backend.

## Backend — status
- Earlier pending items 1-4 appear implemented (read-through only, NOT compiled or tested).
- Fixed: CSV `bulk-add` passed institution id as the audit actor id (now `principal.getId()`).
- `mvn -q clean verify` NOT run: Maven Central blocked (403) in sandbox. javac parse-only: no syntax errors.

## PENDING
1. Run `cd backend && mvn clean verify` where Maven Central is reachable.
2. `GET /api/student/exams/{id}` returns questions before an attempt starts (even for upcoming exams).
   Return them only while the attempt is in_progress. The instructions page shows `questions.length`,
   so add a `questionsCount` field to that response and use it there.
3. CSV import writes two audit rows (service and controller).
4. Broader backend tests (old Flask suite = 116 cases was the spec).
5. Set the real Render URL in `frontend/vercel.json`; set PUBLIC_BASE_URL to the Vercel URL.
6. No API to edit or delete an exam, or edit a question (so no UI for it).

## Notes
- Server-rendered Thymeleaf pages/controllers are still in backend (reachable on the Render URL only). Leave them or remove carefully (SecurityConfig forwards to /error/400,/error/403).
- DEPLOY: Supabase SESSION pooler :5432 (6543 breaks Flyway advisory locks). Env vars: see backend/.env.example.
