# Develop Mahosadha

## Work locally

Use the prerequisites and variables in [INSTALLATION_GUIDE.md](INSTALLATION_GUIDE.md). The backend starts with `cd backend && mvn spring-boot:run`; the frontend starts with `cd frontend && npm run dev`. Keep both running while iterating. The Spring backend exposes health at `/actuator/health`. After signing in, use the frontend origin's `/v3/api-docs` and `/swagger-ui/index.html` for API documentation.

Frontend code lives in `frontend/src/app` (routes), `src/components` (shared UI/editor), and `src/lib` (typed API client). Backend code lives in `backend/src/main/java/dev/mahosadha`, grouped by feature. Controllers translate HTTP requests; services enforce business rules; `JdbcClient` implements persistence. Use API DTOs and Java records for request contracts; never assume frontend validation replaces server validation.

## Offline Myanmar speech recognition

Keep `frontend/public/asr/myanmar.onnx` and `tokens.json` together in the frontend distribution. The browser loads these files and ONNX Runtime Web from the app's origin when an knowledge form opens (about 85 MiB total). `npm run dev` and `npm run build` copy the WebAssembly runtime from the locked npm dependency. The Docker image includes the resulting public assets. No speech API, model server, Python process, or internet connection is needed for inference.

To regenerate the included model only, run `uv run frontend/scripts/export-asr.py` from the repository root. The first conversion downloads Python dependencies and the pinned [freococo/myanmar_asr](https://huggingface.co/freococo/myanmar_asr) files. The script checks the file digests and compares its preprocessing and predictions with the PyTorch reference on the sample recording. Keep the license and attribution files with the converted assets.

## Change the database

Add a forward-only numbered SQL migration under `backend/src/main/resources/db/migration`. Flyway applies it at startup. Do not edit an already applied migration. For production, back up PostgreSQL and test migrations against a staging copy before rollout. The `issues.search_vector` column is generated from the title and transactionally maintained `search_text`. Search uses `websearch_to_tsquery` and a GIN index; measure query plans against representative data before adding a search engine.

## Change the API

Use `/api/v1` for JSON resources. Document endpoints with springdoc annotations when response shapes are non-obvious, and check the generated OpenAPI output. All browser mutations must first fetch `/api/v1/csrf` and send `X-XSRF-TOKEN`. Keep authorization in the backend even when hiding actions in the UI. Google login and session cookies remain backend-owned.

## Check changes

```sh
cd backend && mvn test && mvn package
cd frontend && npm ci && npm run lint && npm run typecheck && npm test && npm run build
docker compose build frontend backend
```

The first two command groups are independent. The Docker build requires a running daemon. Database-backed API tests are opt-in and start a disposable PostgreSQL Testcontainers database with `cd backend && mvn test -Dkb.integration=true`; run them only after approving local database operations. Browser testing with real Google OAuth needs configured credentials; automated tests do not exercise the provider or production reverse proxy. Test both author and non-author permissions before releasing changes.

## Debugging

For a 401, verify an active Google session and invited account. For a 403, check the role, owner, active invitation, and CSRF token. A 409 on edit means another update changed the knowledge version; reload before saving. The backend reads images from private storage only for authenticated users; check bucket configuration and size limits on upload errors. Keep secrets in environment variables, not in logs or version control.
