# AUREON AI roadmap and foundation plan

**Status as of 9 December 2026.** Set 1 shipped the dashboard and PaperPilot previews to development. Set 2 added guided workflows, sourced guidance, localization, evidence, and saved cases. Set 3 prepares the runnable release, its verification, and the submission handoff. Final acceptance includes the live-model and volunteer results and owner-led QA and submission. See the [release checks](docs/RELEASE.md), [evidence pack](codex-evidence/README.md), [PRD](docs/PRD.md), [architecture](docs/ARCHITECTURE.md), and [open decisions](docs/OPEN-QUESTIONS.md).

## Foundation implementation

The deliverable is a reproducible, credential-free local stack. The frontend shell loads, the gateway reaches Core through a smoke route, the other Spring Boot modules start independently, and PostgreSQL is healthy. Product milestones cover authentication, workflow execution, cases, document processing, fraud analysis, resolution guidance, and multilingual behavior.

| Order | Work | Acceptance |
| --- | --- | --- |
| 1. Pin the toolchain | Add the root Maven reactor and Windows and Linux Maven Wrapper entry points. Pin React toolchain and container versions, include the npm lockfile, and record the dependency decision. | Java 17 build and runtime work. Spring Boot and Spring Cloud BOMs resolve. Record Spring AI compatibility for later adoption and use Spring Boot's managed test dependencies. |
| 2. Establish service boundaries | Scaffold Gateway, Core, and the four domain services with separate Dockerfiles and minimal Spring Boot configuration. Add a thin React, TypeScript, and Tailwind shell and a gateway-to-Core health route. | Each backend builds and starts independently. The browser loads the shell. `GET /api/v1/health` through the gateway returns only basic Core health. Domain and detailed operational endpoints remain private. |
| 3. Make startup reproducible | Add Compose with service health checks and PostgreSQL, dummy values in `.env.example`, local ignore rules, and documented startup and stop commands. Provision isolated database credentials where needed for scaffold checks. | The stack starts from a clean checkout with documented demo defaults. Private services and PostgreSQL stay on the Compose network by default. Real secrets and business schemas are outside this checkpoint. |
| 4. Add verification and CI | Add build, lint, and smoke checks and a GitHub Actions workflow. Document port usage, logs, failure recovery, and actual test outputs. | Local or CI logs confirm Java 17 compilation and startup, the frontend build, healthy containers, and usable frontend and gateway endpoints. Review the diff and record any verification that remains pending. |

Use Java 17 in containers and CI. The inspected host's JDK 21 can compile the reactor targeting Java 17. See the [foundation dependency decision](docs/decisions/0001-foundation-toolchain.md).

### Foundation verification

Run these checks from the repository root in PowerShell. The GitHub Actions workflow runs their Linux equivalents.

```powershell
.\mvnw.cmd -v
.\mvnw.cmd --batch-mode verify
npm.cmd --prefix frontend ci
npm.cmd --prefix frontend run lint
npm.cmd --prefix frontend run build
docker compose config --quiet
docker compose up --build --wait
docker compose ps
node tests/foundation-smoke.mjs
node tests/identity-smoke.mjs
node tests/paperpilot-smoke.mjs
node tests/workspace-smoke.mjs
docker compose down
```

For acceptance, confirm frontend HTTP 200, Core health `UP` through the gateway, runtime Java 17, healthy private services, and no default host port exposure for those services or PostgreSQL. Verify rebuilds using the pinned configuration and label local smoke evidence with the environment and exact commands.

## Tournament roadmap

All dates are December 2026 planning targets. The internal feature freeze is December 22 and the planned submission is December 24. The public challenge uses the entrant's workshop date to determine the real deadline. The original capacity estimate is 2–3 hours per day, or 36–54 hours over 18 days. [Official challenge timeline](https://www.geeksforgeeks.org/build-with-codex-access-code)

| Dates | Deliverable | Exit evidence |
| --- | --- | --- |
| 7 Dec | Capture Day 1 requirements, MVP, architecture, and development environment. | Versioned planning documents, repository audit, and foundation plan ready for review. |
| 8 Dec | Validate user needs and competitors, decide ownership, and draft API contracts. | Research notes, requirement decisions, and reviewed contract drafts. |
| 9–10 Dec | Establish Core database ownership, migrations, gateway identity routes, and CI. | Working signup, login, and profile APIs. Verified startup with the existing database volume and smoke checks in CI. |
| 11 Dec | Build the unified frontend and dashboard shell. | Account workflow accessible from the UI, with a shell for the three flagship scenarios. |
| 12–13 Dec | PaperPilot PDF and OCR extraction, then structured analysis and redaction. | Synthetic document fixtures, field measurements, and parser failure tests. |
| 14–15 Dec | ScamShield structural checks and fraud rules, then AI explanations and reporting flow. | Labeled fraud evaluation and evidence-backed example results. |
| 16–17 Dec | LifeBridge verified source and resolution flow, then AccessAI translation and simplification. | Reviewed source registry, cited guidance, and tests in English, Hindi, and Marathi. |
| 18–19 Dec | Core routing and orchestration, followed by multi-service integration and case tracking. | **December 19 checkpoint:** the Marathi job-offer scenario works across all four domain services. |
| 20–21 Dec | Integration, security and AI evaluation, volunteer testing, and defect fixes. | All three flagship flows exercised, regression evidence, and release metrics. |
| 22 Dec | Feature freeze, release candidate, and deployment verification. | Versioned runnable release or live URL, startup verification, and review results. |
| 23–24 Dec | Prepare demo video, README and sanitized Codex evidence pack, verify and submit. | Submission materials checked against the rules and the entrant's confirmed cutoff. |

Defer P1 and P2 work if integration slips. Reassess the date and scope with the project owner if P0 or release verification is at risk. After the tournament, evaluate standalone versions of LifeBridge, PaperPilot, ScamShield, and AccessAI. LearnVerse and LifeSimulator are separate future projects.

### Remaining work in three sets

| Set | Plan dates | Deliverables | Exit criteria |
| --- | --- | --- | --- |
| 1 | 11–13 Dec | Unified dashboard with signup and login, plus PaperPilot PDF text extraction, image and scanned-PDF OCR, redacted findings, page evidence, and checklists. | Browser and API tests cover the three sample document types, credential boundaries, input limits, and parser failures. |
| 2 | 14–19 Dec | ScamShield fraud assessment, LifeBridge verified guidance and complaint drafts, AccessAI localization, and Core workflow routing, saved cases, and integration. | The Marathi job-offer workflow runs across all four domain services. The refund and rental workflows run end to end with the relevant services. |
| 3 | 20–24 Dec | Cross-service and security testing, AI evaluation, volunteer testing, fixes, release candidate, deployment, demo, and evidence pack. | Verify the release metrics and startup, freeze on December 22, and submit by the confirmed cutoff. |

## Lifecycle and evidence

Follow **Requirements → Design → Implementation → Testing → Debugging → Review → Deployment** for each approved increment. For challenge evidence, map problem research to Understand, requirement and milestone decisions to Plan, contracts to Design, commits to Build, verification to Test, defect and regression records to Debug, security and code findings to Review, and repeatable CI and deployment to Automate.

Use low reasoning effort for routine documentation and scaffolding, medium for standard APIs, and medium to high for contract and data design. Use high effort for workflow architecture, difficult debugging, security, and concurrency reviews. Record actual model and effort where available, the reason for the choice, and what was accepted, changed, or rejected. Store only shareable, sanitized evidence.
