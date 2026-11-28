# KYRO — React + Spring Boot + Supabase

- `backend/`  Java 21, Spring Boot 3.3, JPA, Flyway (V1..V5), Spring Security (session + CSRF)
- `frontend/` React 18 + TypeScript + Vite (deploy on Vercel; `/api/*` proxied to Render via `vercel.json`)
- DB: Supabase Postgres (use SESSION pooler, port 5432)
- `render.yaml` at root deploys `backend/` via Docker on Render

Local: `cd backend && mvn verify && mvn spring-boot:run` (needs DATABASE_URL or it falls back to H2 and Flyway fails)
       `cd frontend && npm ci && npm run dev`   (Vite proxies /api -> localhost:8080)

STATUS: frontend done; backend not yet verified with Maven. See HANDOFF.md.
