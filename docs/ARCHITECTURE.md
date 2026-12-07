# AUREON AI system architecture

Day 1 logical design v1.0. Service topology and stack choices follow the [requirements](PRD.md). API schemas, storage details, and implementation choices marked as proposals are tracked in [open decisions](OPEN-QUESTIONS.md).

## Service topology

The React frontend calls the Spring Cloud Gateway. The gateway exposes the public Core API. AUREON Core builds and runs workflows by calling the four domain services over private REST endpoints. Each backend is an independently buildable Spring Boot application with its own configuration, Dockerfile, and tests. The Maven reactor builds the backend from the monorepo.

| Component | Repository path | Proposed local port | Responsibility |
| --- | --- | --- | --- |
| Frontend | `frontend/` | 3000 | React and TypeScript dashboard, intake, accessible results, and case views |
| API Gateway | `gateway/` | 8080 | Public API routing and edge policies |
| AUREON Core | `orchestrator/` | 8081 | Identity, workflow execution and history, cases, and consolidated response |
| LifeBridge | `services/lifebridge/` | 8082 | Verified guidance, resolution plans, and complaint drafts |
| PaperPilot | `services/paperpilot/` | 8083 | PDF extraction, OCR, redaction, and structured interpretation |
| ScamShield | `services/scamshield/` | 8084 | Fraud rules, URL structure checks, and evidence-based risk explanation |
| AccessAI | `services/accessai/` | 8085 | Language identification, translation, and simplification |
| PostgreSQL | `infrastructure/postgres/` | 5432 | Shared instance with isolated service-owned databases and credentials |

In production, expose the frontend and gateway through HTTPS and keep domain services, database, and operational interfaces private. Compose provides local DNS. The initial scope excludes Kafka, Kubernetes, Elasticsearch, and a service-discovery server.

## Data ownership and workflow

- Core owns identity, cases, workflow history, and references to supporting evidence. It enforces ownership on public operations. The proposed design gives Core control of the upload lifecycle and supplies PaperPilot only the authorized file or a scoped reference for processing. Storage backend, retention, deletion, and backup behavior need decisions.
- LifeBridge owns the official source registry and any persistent retrieval data it needs. Treat PaperPilot, ScamShield, and AccessAI as stateless initially where their contracts permit it. Each persistent service runs Flyway against its own database. Services exchange results through contracts and access their own data through service-owned credentials.
- Core classifies intent and validates proposed steps against an approved capability set. It calls services in dependency order and runs independent steps concurrently where useful. For the Marathi job-offer flow it detects language, extracts offer fields, evaluates fraud indicators, gets official guidance, and emits a simplified Marathi result with the relevant evidence and limitations.
- Proposed request behavior is asynchronous. Core persists request status and results, and the client polls the status endpoint. Define restart recovery, idempotency, retry eligibility, and cancellation before implementing execution. Use timeouts, limited retries, and partial results where dependencies permit. AccessAI should preserve facts, amounts, risk levels, and source references when localizing output.

## Draft API surface

| Owner | Method and path | Purpose |
| --- | --- | --- |
| Core | `POST /api/v1/requests` | Start an analysis workflow |
| Core | `GET /api/v1/requests/{id}` | Read workflow status and result |
| Core | `GET /api/v1/cases` | List the user's cases |
| Core | `DELETE /api/v1/cases/{id}` | Delete an owned case and its associated data |
| PaperPilot | `POST /internal/v1/documents/analyze` | Analyze an uploaded document |
| ScamShield | `POST /internal/v1/scams/analyze` | Evaluate fraud indicators |
| LifeBridge | `POST /internal/v1/resolution/plan` | Produce resolution guidance |
| AccessAI | `POST /internal/v1/language/translate` | Translate content |
| AccessAI | `POST /internal/v1/language/simplify` | Simplify explanations |

Publish approved OpenAPI contracts under `contracts/` before implementing corresponding business endpoints. The draft needs additional operations and shared conventions for identity, uploads, ownership, case edits, history, and error responses.

## Technology baseline

| Layer | Planned stack |
| --- | --- |
| UI | React, TypeScript, Tailwind CSS |
| Services | Java 17, Spring Boot, Maven, Spring Cloud Gateway, Spring Security and JWT |
| AI | Spring AI behind service-owned provider adapters. OpenAI is the primary runtime option. Ollama and other providers are optional. A deterministic adapter supports tests. |
| Persistence | PostgreSQL, Flyway, pgvector when vector retrieval is required |
| Input processing | Apache PDFBox, Tesseract, and ZXing for P1 QR analysis |
| Contracts and reliability | OpenAPI, Resilience4j, Spring Boot Actuator |
| Verification | JUnit 6, Mockito, Testcontainers, Playwright, and AI evaluation fixtures |
| Delivery | Docker and Compose, GitHub and GitHub Actions, IntelliJ IDEA, Codex |

The foundation pins Java 17, Spring Boot 4.2.0, Spring Cloud 2026.0.0, and Node.js 26.13.1. It adopts Spring Boot's managed JUnit 6 baseline. Spring AI 2.1.0 is compatible and planned for the first runtime AI integration. Foundation verification uses dummy configuration and needs no AI credentials. [Foundation toolchain decision](decisions/0001-foundation-toolchain.md)

## Security boundaries

| Boundary | Day 1 design requirement |
| --- | --- |
| Identity and authorization | Protect accounts with Spring Security and JWT validation. Hash any passwords the platform stores. Enforce per-user ownership at the resource service. Define private service identity and token trust before real data is processed. |
| Uploads and stored data | Validate media type and size, bound parsing and OCR resource use, redact and minimize sensitive data, and support deletion of uploads and cases. Keep personal data out of ordinary telemetry. |
| Model and tool inputs | Treat user text, extracted documents, retrieved content, and model output as untrusted. Validate structured outputs and enforce the workflow allowlist and data-sharing policy in code. |
| Fraud and external actions | Analyze suspicious URLs structurally without automatically visiting them. Keep complaint drafts and external communications under explicit user control. |
| Guidance and provenance | Restrict guidance to verified sources and record citations, jurisdiction, and review dates. Surface missing or conflicting evidence and uncertainty. |
| Abuse, operations, and public artifacts | Apply rate and upload limits, load secrets from runtime configuration, scan for secret exposure, and publish only synthetic fixtures and sanitized engineering evidence. |

## Planned repository areas

Add source directories and root build or Compose files when their milestones need them. Use `contracts/` for OpenAPI, `knowledge-base/` for official sources, `infrastructure/` for database, storage, and deployment, `tests/` for cross-service checks and synthetic fixtures, `.github/workflows/` for CI, `docs/decisions/` for approved design decisions, and `codex-evidence/` for sanitized lifecycle evidence. The [environment audit](DEVELOPMENT.md) records the current checkout.
