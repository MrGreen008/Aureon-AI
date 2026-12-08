# Development setup and Day 1 audit

## Foundation development

Start the repository with `docker compose up --build --wait`. Docker publishes only the frontend on `127.0.0.1:3000` and the gateway on `127.0.0.1:8080`. Use `docker compose ps --all` for readiness. `postgres-init` exits successfully after preparing Core's database and login. Use `docker compose logs --tail 100 postgres-init gateway orchestrator` for startup diagnostics and `docker compose down` to stop the stack. Compose uses dummy local PostgreSQL passwords. Copy `.env.example` to `.env` for local overrides and set the PostgreSQL admin password before first initialization.

For host builds, use Java 17 and the Maven Wrapper (`.\mvnw.cmd verify` on Windows or `sh ./mvnw verify` on Linux). If using the audited JDK 21, set `JAVA_HOME` to its install directory for the shell and let Maven target Java 17. Use the Node version in `.nvmrc` and run `npm ci`, `npm run lint`, and `npm run build` from `frontend/`. On Windows, `npm.cmd` works when the PowerShell script execution policy blocks `npm.ps1`.

To work on the UI while the Compose gateway is running, stop the Compose frontend with `docker compose stop frontend`, then run `npm run dev` in `frontend/`. Vite serves the UI on port 3000 and forwards health, identity, and document previews to port 8080. The identity and PaperPilot smoke tests create synthetic accounts. [Identity configuration](decisions/0003-core-identity-and-database.md) · [Preview limits](decisions/0004-paperpilot-preview.md)

With the stack running, execute `node tests/paperpilot-smoke.mjs` from the root. From `frontend/`, install Chromium with `npx playwright install chromium` and run `npx playwright test` for dashboard and OCR browser checks. The browser creates its own synthetic images.

Run `node tests/workspace-smoke.mjs` for workflow polling, evidence limits and ownership, and saved cases. The Playwright workspace suite covers the 360 px mobile refund workflow and 1440 px desktop offer and rental workflows. The [workflow decision](decisions/0005-workspace-integration.md) describes optional model configuration and retention.

## Day 1 baseline audit

Checked on 7 December 2026, before foundation implementation.

## Repository

- The checkout was clean on `main`, tracking `origin/main`, at `51bd55e` (`Initial commit`). Git reported an fsmonitor IPC error. The status and history checks succeeded with the command-local `git -c core.fsmonitor=false` override. Remote visibility and synchronization were outside this local check.
- The baseline tracked a short `README.md`, an MIT `LICENSE`, and a Java-oriented `.gitignore`. The foundation needs ignore entries for local environment files, build output, dependencies, and generated local artifacts.
- The initial repository contained three tracked files. The foundation implementation added source entry points and build configuration after this audit.

## Local development environment

| Check | Observed result | Implication |
| --- | --- | --- |
| Host and Git | Windows x64, PowerShell 7.7.0, Git 2.44.0.windows.1 | Git inspection works with the fsmonitor override where needed. |
| Java | Oracle JDK 21.0.2. Direct `java.exe` and `javac.exe` both ran from the JDK installation. `JAVA_HOME` was unset in the shell. | Java 17 was absent from the inspected paths. Compile with `--release 17` and verify the actual Java 17 runtime in CI or containers. Native runs on Java 17 need a local JDK 17. |
| Maven and IDE | IntelliJ IDEA Community 2025.2.6.3 includes Maven 3.9.9. Bundled `mvn.cmd -v` worked using a process-local `JAVA_HOME`. Standalone `mvn` was absent from `PATH`. | Use the Maven Wrapper for a reproducible command-line build once approved. |
| Frontend toolchain | `node --version` returned 26.13.1. `npm.cmd --version` returned 11.20.0. | Node 26 LTS is a candidate for the project pin. [Node.js release schedule](https://nodejs.org/en/about/previous-releases) |
| Docker and Compose | Docker client and server 29.9.3, Compose 5.7.1, context `desktop-linux`. The sandbox denied the Docker named-pipe request. A read-only check outside the sandbox returned the server version. | Engine connectivity was verified outside the sandbox. Image pulls, container startup, and Testcontainers remain to be verified with the foundation. |
| Local ports | A read-only TCP listener check outside the sandbox found no listeners on 3000, 5432, or 8080–8085 at inspection time. | Recheck before starting Compose if a bind fails. |
| WSL | The WSL executable was available. The sandbox denied the distribution-list request. | Docker's direct server-version check established engine access outside the sandbox. WSL distributions were unverified. |
| PostgreSQL and OCR tools | `psql` and `tesseract` were absent from `PATH`. | Verify PostgreSQL through Compose. Verify Tesseract and language data when PaperPilot is implemented. |
