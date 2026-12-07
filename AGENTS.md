# AUREON AI project instructions

## Start each task here

- Read [the PRD](docs/PRD.md), [the architecture](docs/ARCHITECTURE.md), [the open decisions](docs/OPEN-QUESTIONS.md), and [the active plan](PLANS.md) for relevant scope and acceptance criteria. Check the repository state and read any instructions scoped to the files you will change.
- Follow Requirements → Design → Implementation → Testing → Debugging → Review → Deployment. State the bounded deliverable and how it will be verified. Use the approved milestone scope for implementation and confirm material scope or architecture changes with the project owner.
- Day 1 foundation and the Day 2 contract drafts are complete. Days 3 and 4 cover [Core identity and database setup](docs/decisions/0003-core-identity-and-database.md) and CI for those changes. Use the latest project owner instructions to advance the active milestone.

## Code and architecture

- Preserve independent Spring Boot applications for the gateway, AUREON Core, LifeBridge, PaperPilot, ScamShield, and AccessAI. Communicate through versioned REST contracts. Only the owning service accesses its database and applies its migrations.
- Keep Java 17 as the build and runtime baseline unless the owner approves a change. Use the repository's pinned Maven Wrapper, dependency versions, Node version, and frontend lockfile once they exist. Validate Spring Boot, Cloud, and AI compatibility together when updating their versions.
- Keep the gateway thin. Put workflow coordination in Core and domain rules in the responsible service. Validate plans against an approved set of capabilities and preserve evidence, uncertainty, and partial results across services.
- Design security with the feature. Enforce resource ownership at service boundaries, minimize stored and transmitted personal data, and treat uploaded content and model output as untrusted. Analyze suspicious URLs structurally without fetching them. Keep external submissions and communications under explicit user control.
- Use synthetic fixtures and dummy settings. Keep credentials, personal documents, raw prompts, and private chat material out of Git and shared evidence. Distinguish deterministic test output from real runtime AI results.

## Verification and evidence

- Run the relevant [repository checks](PLANS.md#foundation-verification) and record actual commands, results, and limitations. Cover contract compatibility, failure handling, and isolation where affected.
- Record real Codex usage, model and reasoning effort when available, decisions, tests, defects, review findings, and CI or release evidence. Preserve source provenance and update the PRD, architecture, contracts, or plan when behavior changes. Record meaningful design decisions under `docs/decisions/` as they are approved.
