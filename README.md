# Aureon-AI
An AI-powered microservices platform for document intelligence, fraud detection, everyday problem resolution, and multilingual accessibility.

## Run AUREON AI locally

With Docker and the Compose plugin running, start the stack from the repository root.

```sh
docker compose up --build --wait
```

- Open the [dashboard](http://127.0.0.1:3000), create a local account, and choose Quick preview, Guided analysis, or Saved cases.
- Check the [gateway health route](http://127.0.0.1:8080/api/v1/health). It reports Core's basic status.
- Run `node tests/foundation-smoke.mjs` with the Node version in `.nvmrc` to verify the public routes.
- Run `node tests/identity-smoke.mjs` for signup, login, and profile checks with a synthetic account.
- Run `node tests/paperpilot-smoke.mjs` for document analysis and invalid-input checks.
- Run `node tests/workspace-smoke.mjs` for the flagship workflows, case state, and account isolation.
- Run `docker compose down` to stop the stack. The local PostgreSQL volume persists across runs.

The local release uses reviewed guidance by default and requires no AI credentials. The optional live overview uses a configured provider. See the [release checks](docs/RELEASE.md), [demo and submission handoff](docs/SUBMISSION.md), and [development setup](docs/DEVELOPMENT.md#foundation-development).

## Project planning

The local dashboard supports account signup, transient document previews, guided multi-service workflows, and saved cases. The roadmap tracks the release checks.

- [Product requirements and MVP scope](docs/PRD.md)
- [System architecture](docs/ARCHITECTURE.md)
- [Day 2 API contracts](contracts/README.md) and [product validation notes](docs/VALIDATION.md)
- [Open decisions and requirements gaps](docs/OPEN-QUESTIONS.md)
- [Development setup and local environment audit](docs/DEVELOPMENT.md)
- [Roadmap and foundation implementation plan](PLANS.md)
- [Persistent project instructions](AGENTS.md)
- [Codex evidence pack](codex-evidence/README.md)
