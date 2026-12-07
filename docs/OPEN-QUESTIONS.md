# Open decisions and requirements gaps

The Day 1 priorities remain the release baseline. The proposed resolutions below are inputs to the next design review.

## Conflicts and overlaps

| Area | Issue | Proposed resolution |
| --- | --- | --- |
| QR, email, and speech | FR-03 and FR-05 describe these capabilities broadly. QR decoding, email header analysis, and speech are P1 in the detailed scope. | Keep SMS, pasted text, job offers, and URL structure in P0. Treat pasted email bodies as text where supported. Keep specialist email header and QR handling and speech in P1. |
| Translation priority | Generic translation lacks a separate priority row, while the P0 job-offer demo requires translation and a Marathi response. | Include translation for the required P0 workflows. Define the scope and acceptance criteria for standalone translation separately. |
| Redaction meaning | P0 calls for sensitive data redaction without defining affected outputs or whether users need an edited PDF export. | Define redaction targets and required handling before storage, model calls, output, and export. Agree on whether text redaction satisfies P0. |
| Deadline and capacity | The internal plan allows roughly 36–54 hours across 18 dates. P0 spans six backend apps, three demos, and release evidence. The public deadline is relative to the workshop. | Verify the entrant's cutoff and use the December 19 integration checkpoint to reassess schedule. Defer optional work first and bring any P0 reduction to the owner. |

## Decisions needed before affected work

| Decision | What to define | Needed by |
| --- | --- | --- |
| Public identity hardening | Decide email verification, account recovery, refresh and revocation, rate limits, durable signing keys, and workload credential provisioning. [Local identity decision](decisions/0003-core-identity-and-database.md) | Before public access or private capability integration, as applicable |
| API review | Review the [Day 2 drafts](../contracts/README.md), including evidence deletion and partial results, against the flagship workflows. | Business endpoint implementation |
| Execution lifecycle | Set workflow and dependency deadlines, transient error categories, lease duration, retry budgets, and whether later milestones need user cancellation. | Core workflow implementation |
| Storage and privacy | Decide upload storage and encryption, retention for saved and unsaved analyses, deletion of derived data, history and backups, provider disclosure and retention terms, and what can leave the platform. Review applicable privacy obligations before public use. | Real data handling |
| Document boundaries | Confirm the draft file and page limits. Choose decoded image limits, OCR language packs, scanned document behavior, and confidence thresholds. | PaperPilot design |
| Source governance | Decide supported consumer categories, initial official-source list, provenance and review cadence, retrieval approach and pgvector need, and behavior when no verified answer exists. | LifeBridge design |
| Fraud evaluation | Define risk levels, evidence requirements, evaluation labels, and thresholds for precision, recall, and false negatives. Validate structural checks without visiting submitted URLs. | ScamShield design |
| Language and accessibility | Specify UI localization versus translated results, mixed-language inputs, language override, supported OCR languages, and an accessibility conformance and device test target. | UI and AccessAI design |
| Runtime AI and cost | Choose the provider, model, budget and quotas, approved data handling, output schema validation, and outage behavior. Confirm actual runtime API access independently of Codex or ChatGPT access. | First real model integration |
| Release acceptance | Freeze fixture sets, routing and extraction scoring, coverage scope, performance environment and input sizes, volunteer test plan, and release defect criteria. | Evaluation and release preparation |
| Deployment and submission | Choose hosting or runnable release delivery, public repository readiness, release operator, and backup and recovery expectations. Confirm workshop eligibility and cutoff, and check provisional name availability before public launch. | Submission and release |
