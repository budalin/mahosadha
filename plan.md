# Engineering Knowledge Knowledge Base

Build a private, searchable engineering knowledge base in incremental end-to-end slices using Next.js, Spring Boot, PostgreSQL, and private object storage.

## Summary

The workspace is empty (no source files or Git repository), so this is a greenfield application. Deliver an invite-only, authenticated knowledge base with owner/admin edits, reversible knowledge archiving, rich technical documentation, searchable issues, microservice registry, interactions, tests, containers, and operational guides. Do not commit or deploy automatically.

## Product scope and assumptions

- Initial users: invited engineers. Only allowlisted, Google-verified email addresses can sign in; one or more admin emails are bootstrapped from configuration. Admins manage invites and roles; developers create issues, edit/archive their own issues, edit/delete their own comments, and like/comment on other developers' issues. Admins may moderate any knowledge/comment. No permanent knowledge deletion in the initial release.
- All knowledge content is private to authenticated users. Archived issues remain viewable through direct links and history, but are excluded from default discovery and do not accept new comments/likes; restoration is owner/admin only. History records every knowledge create/edit/archive/restore with actor, time, and before/after snapshot. No public sharing or external integrations in MVP.
- MVP includes private image uploads (not arbitrary file attachments); code blocks, tables, checklists, links, and pasted text work in the editor. To avoid orphaned uploads, first save an knowledge, then enable image insertion in its editor. Other attachments, inline collaboration, notifications, Jira/GitHub/GitLab integrations, search engines, and broad caching are later enhancements.
- "Popular" means most likes (tie-break by recent updates); "frequently accessed" means most knowledge-detail views over the last 30 days, recorded at most once per user per knowledge per day to avoid reload noise. Searches are not counted as views.
- Types, categories, and environments are seeded reference data exposed via API rather than permanent Java enums; labels are user-managed strings normalized case-insensitively. UTC timestamps everywhere. A missing RCA/resolution is permitted while writing an knowledge, but title, description, type, category, and environment are required. Cap page sizes and content/image sizes.

## Proposed architecture and trade-offs

- `frontend/`: Next.js App Router + React + TypeScript, server-render authenticated shells and listing/detail data where practical, client islands for Tiptap editor, filters, and mutations. Accessible design system via Tailwind CSS with deliberate typography, restrained neutral/ink palette, keyboard-visible focus, and responsive layout. React Hook Form + Zod for UI validation; server is authoritative. Vitest + Testing Library; Playwright for critical browser journeys.
- `backend/`: Java (supported LTS) + Spring Boot, Spring Security OAuth2 client, Spring Data JPA/JDBC as appropriate, Bean Validation, Flyway, springdoc OpenAPI, Actuator; feature packages `identity`, `issues`, `discovery`, `services`, `interactions`, `media`, and `common`. Within a feature use controller/DTO, application service, persistence, and small domain rules rather than speculative interfaces. `discovery` exposes a query interface so PostgreSQL full-text search can later be replaced by OpenSearch without changing HTTP contracts.
- `database`: PostgreSQL for transactional consistency, relational filters, and built-in full-text search (weighted `tsvector` + GIN, GIN on labels if needed, btree indexes on filter/sort columns). One store is cheaper/simpler than OpenSearch + sync jobs at this scale. Persist a plain-text extraction of rich fields for search, updated transactionally. Use a server-side filtered, whitelisted, bounded pagination query (including stable tie-breakers); measure `EXPLAIN ANALYZE` on representative data before adding caches or a dedicated engine. Search relevance is meaningful only when a query is supplied; otherwise default to newest.
- `media`: private S3-compatible storage; MinIO in Docker Compose and managed object storage in production. Backend validates type, bytes, dimensions where practical, and owner/knowledge association; uploads through backend, serves images via authenticated endpoint with safe response headers; object keys are opaque and never public. Remove orphaned objects via a documented reconciliation/cleanup job; avoid exposing internal MinIO endpoints to the browser.
- `auth`: Google authorization-code login handled by Spring Security. OAuth state and browser session are server-side (Spring Session JDBC/PostgreSQL, for multi-instance readiness); browser receives Secure/HttpOnly/SameSite=Lax session cookie, not a localStorage token. A same-origin Next.js reverse proxy forwards `/api/v1/*`, `/oauth2/*`, `/login/oauth2/*`, and logout/CSRF paths to Spring Boot in local Docker and Vercel; forwarded origin/redirect URI, `Set-Cookie`, and `Location` must be verified end to end. Register Google's callback at the public frontend origin. Server-side Next fetches forward cookies. CSRF is enabled on mutations (including logout) with a same-origin CSRF token endpoint/header; strict origin/host allowlists, no wildcard CORS, and safe redirect targets. Verify Google's email_verified and stable `sub`; email must match an active invite and roles come from the DB (not OAuth claims). If platform rewrites do not preserve required headers/cookies, replace them with explicitly tested Next route-handler proxying before declaring deployment ready.
- Deployment: Vercel hosts Next.js; a Java-capable host (e.g., Render/Fly.io) hosts the backend; managed PostgreSQL with TLS/backups; private S3-compatible bucket; HTTPS from Vercel proxy to backend. Keep backend reachable only through a protected ingress when host supports it; otherwise enforce app auth, strict proxy trust, and rate limits. Config/secrets are environment variables. Multi-stage independent Dockerfiles; `docker compose up --build` starts frontend, backend, PostgreSQL, and MinIO. Document backend region alignment, upload limits, session schema, OAuth redirect URIs, database backups, and costs.

## Database design

- `users(id uuid PK, google_sub unique, email citext unique, display_name, avatar_url, role [ADMIN|DEVELOPER], active, created_at, updated_at)`; `invites(id, email citext unique, role, active, invited_by, created_at)`; no implicit account creation without invite; bootstrap admin invitation through configured address(es).
- `issues(id uuid PK, title, description jsonb, root_cause jsonb, resolution jsonb, troubleshooting jsonb, prevention jsonb, type_id, category_id, environment_id, status [ACTIVE|ARCHIVED], creator_id, modified_by, created_at, updated_at, archived_at, version, search_text/tsvector)`; `issue_revisions(id, issue_id, version, actor_id, action, snapshot jsonb, created_at)`; optimistic locking prevents silent overwrite.
- `issue_types`, `categories`, `environments` reference records with slug unique and display label; `labels(id, normalized_name unique, name)`; `issue_labels(issue_id,label_id PK)`; `microservices(id, name unique, description, owner_team, repository_url, documentation_url, technology_stack, environment_details, created_at, updated_at)`; `issue_microservices(issue_id,microservice_id PK)`; `related_issues(issue_id,related_issue_id PK)` uses canonical ordered pairs, no self-links, references validated.
- `likes(issue_id,user_id PK, created_at)` prevents duplicates under concurrency; `comments(id,issue_id,author_id,body,created_at,updated_at)` with authorization checks; `issue_views(issue_id,user_id,view_date PK)` supports bounded 30-day popularity queries; `issue_images(id,issue_id,uploader_id,storage_key,mime_type,byte_size,created_at)` with authorization-gated read. Spring Session tables via Flyway/official SQL. Foreign keys, timestamp/active, join and sort indexes; revisions retain history even if knowledge is archived.

## REST API contract (prefix `/api/v1`, JSON unless noted)

- Identity: `GET /me`, `GET /csrf`, `GET/POST /admin/invites`, `PATCH /admin/invites/{id}`, `PATCH /admin/users/{id}/role`; auth start `GET /oauth2/authorization/google`, callback `GET /login/oauth2/code/google`, `POST /logout`.
- Discovery: `GET /dashboard` (recent, most-liked, 30-day most-viewed, bounded lists), `GET /issues?q=&type=&category=&environment=&label=&serviceId=&creatorId=&createdFrom=&createdTo=&updatedFrom=&updatedTo=&sort=&page=&size=`; filters combine with AND, multiple values of one facet use OR. Result includes total/page/size, light knowledge cards and counts; do not return full document bodies in lists.
- Issues: `POST /issues` (201 + Location), `GET /issues/{id}`, `PUT /issues/{id}` (version precondition; 409 on collision), `POST /issues/{id}/archive`, `POST /issues/{id}/restore`, `GET /issues/{id}/revisions`, `GET /issues/{id}/related`; `POST /issues/{id}/images` (multipart), `GET /issues/{id}/images/{imageId}` (authenticated).
- Interactions: `PUT /issues/{id}/like` and `DELETE /issues/{id}/like` idempotent; `GET/POST /issues/{id}/comments`, `PATCH/DELETE /issues/{id}/comments/{commentId}` (comment deletion is permitted for owner/admin only, with audit metadata). Views increment via explicit idempotent `POST /issues/{id}/views` once daily rather than GET side effects.
- Registry/reference: `GET /microservices`, `GET /microservices/{id}` (includes paged linked issues via `GET /issues?serviceId=`), `POST/PATCH /microservices/{id}` admin-only writes, `GET /reference-data`. Document response shapes/examples and error envelope `{code,message,fieldErrors,requestId}` in OpenAPI. Pagination bounds, validation, 401/403/404/409/422/429 semantics, sort allowlist, and no sensitive fields exposed. Clarify status for CSRF failures as 403.

## UI/UX structure

- Desktop: compact left rail (Dashboard, Issues, Services, Admin for admins), top search/new-knowledge action, central reading column and contextual metadata rail; mobile: compact header/drawer and single-column content, accessible focus ordering.
- Dashboard: recent, popular, frequently accessed cards with service/type/author metadata, meaningful empty states.
- Issues: search box, URL-backed multi-filter chips/date ranges, sort, result cards with snippet and relevance, page controls; clear filters; loading/error/empty feedback.
- Detail: title/status, creator/update/history, labels/service chips/related links, sectioned description/RCA/resolution/steps/prevention, image/code rendering, counts, like and chronological comments, accessible archive/restore/edit actions.
- Create/edit: concise metadata panel plus progressive technical sections using Tiptap StarterKit + task lists, table, links, image, code syntax extension, markdown shortcuts; safe paste/sanitized rendering, autosave deliberately out of MVP to avoid conflicted versions; unsaved-change warning and explicit Save. Service management list/detail and admin invite/role screen.

## Implementation Steps

1. Initialize `frontend/`, `backend/`, root Compose/.env examples, formatter/linter/test runners, and a short capability spec/ADR for the auth/proxy and search choices; define OpenAPI/DTO conventions and run skeleton builds.
2. Add Flyway schema/seed reference values, backend security/Google OAuth/allowlist/admin bootstrap, session+CSRF, same-origin Next proxy, sign-in and account/admin UI. Verify unauthenticated, uninvited, developer, and admin paths before progressing.
3. Implement knowledge create/list/detail/edit/archive/restore with versioning, revision history, related issues, Tiptap JSON storage/rendering, validation, and responsive UI; test permissions and conflict handling.
4. Implement registry, knowledge-service links, dynamic labels/reference data, browse-by-service and corresponding UI; verify filtering and relation integrity.
5. Implement PostgreSQL full-text discovery and multi-filter sorting/pagination, dashboard recent/popular/viewed signals; benchmark representative indexes and verify stable pagination/read behavior.
6. Implement likes/comments, uniqueness and moderation rules, counts, chronological paging, and per-user/day view logging; concurrency/security tests.
7. Add private image storage and safe rendering/upload endpoints; integration test size/MIME/access controls and lifecycle.
8. Complete tests, independent multi-stage Docker builds, Compose smoke test, OpenAPI verification, Vercel/backend configuration templates, security/a11y/performance review; author `README.md`, `INSTALLATION_GUIDE.md`, `DEVELOPMENT_GUIDE.md`, `USAGE_GUIDE.md`, `DEPLOYMENT_GUIDE.md` to match actual behavior.

## Files to Modify

- New root: `compose.yaml`, `.env.example`, `.gitignore`, `README.md`, the four required `*_GUIDE.md` files; optional `docs/adr/` only for decisions with lasting trade-offs.
- New frontend: `frontend/package.json`, `frontend/next.config.*`, `frontend/Dockerfile`, `frontend/src/app/**`, `frontend/src/features/**`, `frontend/src/components/**`, `frontend/src/lib/**`, test and Playwright configuration.
- New backend: `backend/pom.xml`, `backend/Dockerfile`, `backend/src/main/java/**` by feature, `backend/src/main/resources/application*.yml`, `backend/src/main/resources/db/migration/**`, `backend/src/test/**`.

## Verification

- [ ] `cd backend && ./mvnw test` (unit, MockMvc security/validation, repository/API integration with PostgreSQL Testcontainers); `./mvnw package` and generated OpenAPI smoke check.
- [ ] `cd frontend && npm ci && npm run lint && npm run typecheck && npm run test && npm run build`; Playwright on desktop/mobile for sign-in gate, create/edit/archive/restore, search filters, service linking, like/comment and image upload (test OAuth via test-only stub or controlled test provider; separately validate real Google in staging).
- [ ] `docker compose up --build -d`, health checks and local critical-path smoke tests, `docker compose build frontend backend`; avoid applying to existing databases.
- [ ] Test same-origin OAuth callback/cookies/CSRF on a Vercel preview + hosted backend with real configured credentials; this cannot be claimed verified locally without provider credentials/deployed infrastructure.
- [ ] Audit authorization matrix, XSS/link/URL/image and upload controls, concurrent duplicate likes/optimistic updates, responsive keyboard/WCAG checks, `EXPLAIN ANALYZE` on search and dashboard queries; verify guides against actual commands.

## Risks/Considerations

- OAuth provider credentials, Vercel/Java host, managed database and object storage are external prerequisites: deliver reproducible local setup and deployment instructions; do not claim production authentication/deployment verified without those resources.
- Same-origin reverse proxy is security-critical: cookie, OAuth callback, CSRF and forwarding behavior must pass integration and hosted-preview checks; never fall back to cross-site browser cookies/localStorage JWTs silently.
- Full-text search of structured editor JSON needs deterministic plain-text extraction, index update on edits, and sanitized display; avoid feeding rich JSON directly into `to_tsvector`. Images and archived content require explicit retention and access semantics.
- No automatic commits, database operations against user data, real-world API side effects, or permanent knowledge deletion. Local ephemeral test databases/Compose storage are the only intended test targets.
