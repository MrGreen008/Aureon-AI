# AUREON AI Codex evidence pack

AUREON links document evidence to fraud warnings, official guidance, and a saved follow-up case. The initial audience is people in India working through offers, refund disputes, and rental terms in English, Hindi, or Marathi.

| Submission stage | Evidence and outcome |
| --- | --- |
| Understand | The project owner supplied the requirements. Codex organized the flagship scenarios, privacy boundaries, and release targets. [PRD](../docs/PRD.md) · [Public workflow research](../docs/VALIDATION.md) |
| Plan | The owner approved the milestone structure and chose manual promotion to QA. Codex captured acceptance criteria, open decisions, API contracts, and the service boundaries. [Roadmap](../PLANS.md) · [Contracts](../contracts/README.md) · [Architecture](../docs/ARCHITECTURE.md) |
| Build | Codex implemented the local platform, evidence extraction, guided analysis, and saved cases. The owner directed implementation in milestone-sized changes. [Set 1 log](daily-logs/2026-12-08-set-1.md) · [Set 2 log](daily-logs/2026-12-08-set-2.md) |
| Test | The automated suite covers contracts, authentication, account isolation, the three flagship scenarios, mobile and desktop Chromium, OCR, routing, latency, and backend business coverage. [Release verification](../docs/RELEASE.md) |
| Review | Release evaluation identified routing omissions, a warning on protective advice, and dropped fields when one line contained multiple terms. Codex added regressions and recorded remaining acceptance dependencies. [Release evaluation](../tests/release-evaluation.mjs) · [Release review](../docs/RELEASE.md) |
| Document | Startup, release reproduction, the demo walkthrough, and the volunteer evaluation rubric are versioned with the application. [Startup](../README.md) · [Demo and submission](../docs/SUBMISSION.md) · [Volunteer kit](../docs/VALIDATION.md#volunteer-checks) |
| Ship | The runnable candidate uses Docker Compose on loopback and synthetic fixtures. The owner controls QA promotion and submission. [Runnable release](../docs/RELEASE.md#run-the-release-candidate) |
| Automate | GitHub Actions runs the foundation and integration checks, exercises an outage, and publishes scoped JaCoCo evidence. [Workflow](../.github/workflows/foundation.yml) |

## Codex and reasoning effort

The owner reported GPT‑6.2 Sol with high reasoning effort at the start. High effort fits service design, privacy review, and debugging across browser, Java, and Docker. The roadmap records where lower effort fits routine scaffolding or documentation. The dated logs describe actual work and the verification available for it. Product runtime model settings are tracked independently in the release checklist.

- [Day 1 requirements and foundation](daily-logs/2026-12-07.md)
- [Day 2 validation and contract work](daily-logs/2026-12-08.md)
- [Days 3 and 4 identity and CI](daily-logs/2026-12-08-days-3-and-4.md)
- [Set 3 release verification](daily-logs/2026-12-09-set-3.md)

All inputs and examples in this pack are synthetic. The pack contains decisions and verifiable outputs from the repository.
