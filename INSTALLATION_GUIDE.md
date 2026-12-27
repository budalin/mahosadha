# Install and run Mahosadha

## Prerequisites

Use Docker with Compose for the full local stack. For host development, use Java 17+, Maven 3.9+, Node.js 22+, npm, PostgreSQL 16+, and an S3-compatible private bucket (MinIO locally).

## Configure Google sign-in

1. In Google Cloud Console, create a project and configure the OAuth consent screen. Use a suitable internal or external app mode for your organization.
2. Create a **Web application** OAuth client. Add `http://localhost:3000/login/oauth2/code/google` as an authorized redirect URI. Add `http://localhost:3000` as an authorized JavaScript origin if required by the console.
3. Copy `.env.example` to `.env` and set `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, and `ADMIN_EMAILS` (comma-separated verified Google email addresses). Do not commit `.env`.
4. Keep `PUBLIC_ORIGIN=http://localhost:3000` for local Compose. The initial admin email is inserted into the invitation allowlist on startup; the admin signs in and invites other accounts.

## Optional local admin login (development only)

To sign in without Google OAuth on a local development machine, set `LOCAL_ADMIN_ENABLED=true` and a password of at least 8 characters in `.env`:

```sh
LOCAL_ADMIN_ENABLED=true
LOCAL_ADMIN_USERNAME=admin
LOCAL_ADMIN_PASSWORD=choose-a-local-password
LOCAL_ADMIN_EMAIL=local-admin@localhost
```

Then restart the stack (`docker compose up --build`). A "Local development" sign-in form appears on the sign-in page; sign in with `LOCAL_ADMIN_USERNAME` and `LOCAL_ADMIN_PASSWORD`. The account is seeded as an `ADMIN` on startup and remains subject to the same invite and permission checks as other users.

This bypasses Google identity entirely, so keep it disabled everywhere except a disposable local environment. Never set it in a deployed environment, and do not reuse a real password. It is ignored unless `LOCAL_ADMIN_ENABLED=true` **and** `LOCAL_ADMIN_PASSWORD` is set; the endpoint returns 404 while disabled.

## Run with Docker

From the project root:

```sh
docker compose up --build
```

Open `http://localhost:3000`. Compose starts PostgreSQL, MinIO, a one-time bucket initialization container, the backend on port 8080, and the frontend on port 3000. Database migrations run automatically through Flyway. Do not point the Compose stack at an existing production database.

## Run services separately

Start PostgreSQL and MinIO locally and create the private bucket specified by `S3_BUCKET`. Set variables from `.env.example` in your shell, with `DB_URL=jdbc:postgresql://localhost:5432/knowledge` and `BACKEND_ORIGIN=http://localhost:8080`. Run:

```sh
cd backend && mvn spring-boot:run
cd frontend && npm ci && npm run dev
```

These are two separate terminals. The Next.js rewrite destination is captured at build/dev server startup, so restart Next.js after changing `BACKEND_ORIGIN`. The database user needs permission to create the `citext` extension and run migrations. Local insecure HTTP cookies are allowed only because `COOKIE_SECURE` defaults to false; set it to true under HTTPS.

## Troubleshooting

- **Sign-in says not invited:** the Google account email must be verified and exactly match an active invitation. Start with an address in `ADMIN_EMAILS`. For local development without Google, see "Optional local admin login" above.
- **Redirect URI mismatch:** check the Google console and `PUBLIC_ORIGIN`; they must describe the same public frontend origin.
- **Database connection refused:** check PostgreSQL readiness and the `DB_URL` host. Within Compose it must be `db`, not `localhost`.
- **Image upload fails:** check MinIO readiness, bucket creation, and S3 credentials. Only PNG/JPEG files up to 5 MB are accepted.
- **MinIO image pull denied:** Compose uses publicly available Chainguard MinIO images pinned by digest; the old `minio/minio` and `minio/mc` Docker Hub repositories are no longer available. Re-pull with `docker compose pull storage storage-init`. The client uses the `latest-dev` variant because the minimal client image does not contain `/bin/sh` for bucket initialization.
- **Changes return 403:** reload to obtain a fresh CSRF token; the UI fetches one automatically before mutations.
