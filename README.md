# Aureon-AI
An AI-powered microservices platform for document intelligence, fraud detection, everyday problem resolution, and multilingual accessibility.

## Run the local foundation

With Docker and the Compose plugin running, start the stack from the repository root.

```sh
docker compose up --build --wait
```

- Open the [dashboard](http://127.0.0.1:3000), create a local account, and preview a PDF, PNG, JPEG, or pasted text.
- Check the [gateway health route](http://127.0.0.1:8080/api/v1/health). It reports Core's basic status.
- Run `node tests/foundation-smoke.mjs` with the Node version in `.nvmrc` to verify the public routes.
- Run `node tests/identity-smoke.mjs` for signup, login, and profile checks with a synthetic account.
- Run `node tests/paperpilot-smoke.mjs` for document analysis and invalid-input checks.
- Run `docker compose down` to stop the stack. The local PostgreSQL volume persists across runs.

The foundation uses dummy local configuration and requires no AI credentials. See [development setup and diagnostics](docs/DEVELOPMENT.md#foundation-development).

## Project planning

The local dashboard supports account signup, login, and transient PaperPilot previews. The roadmap organizes the remaining product work and release checks.

- [Product requirements and MVP scope](docs/PRD.md)
- [System architecture](docs/ARCHITECTURE.md)
- [Day 2 API contracts](contracts/README.md) and [product validation notes](docs/VALIDATION.md)
- [Open decisions and requirements gaps](docs/OPEN-QUESTIONS.md)
- [Development setup and local environment audit](docs/DEVELOPMENT.md)
- [Roadmap and foundation implementation plan](PLANS.md)
- [Persistent project instructions](AGENTS.md)
