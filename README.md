# Mahosadha: Engineering Knowledge Knowledge Base

An invite-only place to record engineering incidents, bugs, root causes, fixes, troubleshooting procedures, and the services they affect.

## What is included

- Google sign-in with an invitation allowlist, admin/developer roles, server-side sessions, and CSRF protection.
- Knowledge creation, editing with optimistic versions, archiving/restoring, related issues, and change history.
- Technical rich text (Tiptap), private PNG/JPEG images, labels, and microservice relationships.
- PostgreSQL full-text search, filters, dashboard, likes, comments, and daily unique view counts.
- Next.js frontend, Spring Boot REST backend, PostgreSQL, MinIO for local image storage, and independent Docker builds.

## Architecture

The browser accesses Next.js on one origin. Next.js forwards `/api/v1`, `/oauth2`, `/login/oauth2`, and `/logout` to Spring Boot; Google redirects back to that frontend origin. Spring Boot owns OAuth, permissions, data writes, sessions, search, and authenticated image delivery. PostgreSQL is the primary data store; private S3-compatible storage holds image bytes. The backend is a feature-organized modular monolith (`identity`, `issues`, `discovery`, `interactions`, `services`, `media`).

```
frontend/   Next.js App Router, React, TypeScript, Tiptap
backend/    Spring Boot, Spring Security, JDBC, Flyway, OpenAPI
compose.yaml  PostgreSQL + MinIO + backend + frontend
```

## Start locally

See [INSTALLATION_GUIDE.md](INSTALLATION_GUIDE.md) for Google OAuth setup and environment variables. After creating `.env`, run `docker compose up --build`; visit `http://localhost:3000`. The configured `ADMIN_EMAILS` address must sign in first to invite others. Real Google credentials are required to complete sign-in.

Run checks independently:

```sh
cd backend && mvn test && mvn package
cd frontend && npm ci && npm run lint && npm run typecheck && npm test && npm run build
```

OpenAPI is served at `http://localhost:3000/v3/api-docs` for an authenticated session and the Swagger UI at `/swagger-ui/index.html`. The backend health endpoint is `/actuator/health`. See [DEVELOPMENT_GUIDE.md](DEVELOPMENT_GUIDE.md) for development workflow, [USAGE_GUIDE.md](USAGE_GUIDE.md) for user tasks, and [DEPLOYMENT_GUIDE.md](DEPLOYMENT_GUIDE.md) for Vercel/Java deployment.

There are no screenshots yet. Live Google OAuth, Vercel rewrites, database-backed API flows, and Docker Compose require external credentials and a running Docker daemon; build success alone does not verify these integrations.
