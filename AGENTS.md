# Repository Guidelines

## Project Structure

`frontend/` contains the Next.js App Router application: routes in `src/app`, shared UI in `src/components`, API access in `src/lib`, and browser assets in `public/`. `backend/` is a Java 17 Spring Boot application; feature packages live under `src/main/java/dev/mahosadha` (`identity`, `issues`, `discovery`, `interactions`, `services`, and `media`). Backend tests are under `src/test/java`; Flyway migrations are in `src/main/resources/db/migration`. `compose.yaml` runs the local stack. See the installation and development guides for setup details.

## Build, Test, and Development

- `docker compose up --build` starts the full local stack (requires configured `.env` and Docker).
- `cd backend && mvn spring-boot:run` starts the API; `cd frontend && npm run dev` starts the UI.
- `cd backend && mvn test && mvn package` runs backend tests and packages the app.
- `cd frontend && npm ci && npm run lint && npm run typecheck && npm test && npm run build` installs dependencies and checks/builds the UI.
- `docker compose build frontend backend` builds both service images.

## Code Style and Changes

Follow existing patterns: TypeScript/React components and variables use camelCase, React components use PascalCase, and Java types use PascalCase with camelCase methods. Keep frontend code formatted consistently with neighboring files and satisfy the configured ESLint rules. Organize backend code by feature; keep HTTP handling in controllers, business rules in services, and request contracts in DTOs or records. Add database changes as new numbered Flyway migrations; never edit an applied migration. Keep credentials in environment variables and out of source control.

## Testing

Frontend tests use Vitest and should use the `*.test.ts` or `*.test.tsx` naming pattern. Backend tests use JUnit via Maven. Add or update focused tests for behavior changes, then run the relevant checks above. Database-backed Testcontainers tests are opt-in: `cd backend && mvn test -Dkb.integration=true`.

## Commits and Pull Requests

Git history is not available in this checkout, so no repository-specific commit convention could be confirmed. Use a short imperative commit subject, such as `Fix knowledge search filters`. Pull requests should explain the user-visible change, list validation commands and results, link related work when available, and include screenshots for UI changes. Call out configuration or migration steps when applicable.
