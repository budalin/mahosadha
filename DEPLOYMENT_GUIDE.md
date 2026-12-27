# Deploy Mahosadha

## Architecture

Deploy `frontend/` to Vercel, the Spring Boot backend to a Java-capable container host such as Render, PostgreSQL to a managed provider with backups and TLS, and images to a private S3-compatible bucket. Next.js proxies browser API and Google OAuth routes to the backend so session cookies remain first-party. Vercel is not a host for a long-running Spring Boot server.

## Set up the backend and database

1. Create a managed PostgreSQL database. Use a dedicated least-privilege application user that can apply Flyway migrations and install `citext` during initial provisioning. Configure backups and retention.
2. Create a private S3-compatible bucket. Supply `S3_ENDPOINT`, `S3_REGION`, `S3_BUCKET`, `S3_ACCESS_KEY`, and `S3_SECRET_KEY`; grant only the required object operations. The backend currently uses path-style URLs.
3. Build `backend/Dockerfile` on the Java host. Set `DB_URL` (a JDBC PostgreSQL URL, including TLS settings if required), `DB_USER`, `DB_PASSWORD`, `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `ADMIN_EMAILS`, `PUBLIC_ORIGIN=https://<frontend-domain>`, and `COOKIE_SECURE=true`. Configure the container health check at `/actuator/health`. Protect the backend ingress where the platform permits, and limit connection pools to fit the managed database tier.

## Deploy the frontend

Import `frontend/` as the Vercel project root. Set `BACKEND_ORIGIN=https://<backend-domain>` in Vercel's build environment, not as a `NEXT_PUBLIC_` variable; rebuild after changes. Register `https://<frontend-domain>/login/oauth2/code/google` as a Google OAuth redirect URI. Use the same frontend origin in `PUBLIC_ORIGIN` on the backend. Do not expose secrets as client-side variables.

## Validate before release

- Verify TLS, exact Google callback, allowed admin email, uninvited login denial, secure HttpOnly SameSite session cookie, proxy `Set-Cookie`/`Location`, logout, and CSRF-protected writes on a Vercel preview.
- Verify author/admin versus other-developer edits, archive/restore, search, duplicate like prevention, comments, and authenticated image reads in staging.
- Confirm database migration/backup/restore, object bucket privacy, log redaction, query performance, and responsive/keyboard accessibility. Application writes are limited to 60 per user/minute using PostgreSQL; configure ingress-level IP/bot rate limiting for pre-login OAuth starts.
- Roll back the frontend/backend images together if the smoke test fails. Database migrations are forward-only; design new migrations to be compatible with both application versions during rollout and restore from backup only after an explicit data-recovery decision.

The backend currently has no automated production deployment configuration, pre-login OAuth rate limiter, or external observability integration. Do not treat a local build as proof of a production-ready deployment. Review hosted reverse-proxy behavior and operational controls before exposing the application.
