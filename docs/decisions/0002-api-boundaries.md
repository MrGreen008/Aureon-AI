# 0002. Workflow and case API boundaries

**Date** 8 December 2026

**Status** Proposed for implementation review

The [Day 2 contracts](../../contracts/README.md) define the public Core API and the four private domain APIs. Core owns workflow and case state. Domain services own the execution and response shape for their capabilities.

## Ownership and authorization

| Owner | Data and decisions |
| --- | --- |
| Core | Account-scoped uploads, workflows and history, saved cases, case links, and action completion. Core persists case progress using steps originating in a LifeBridge plan. |
| PaperPilot | Extracted fields and redacted page evidence delivered to Core. Core streams bytes from its own evidence storage after authorizing access. |
| ScamShield | Evidence-based risk, limitations, verification suggestions, and a reporting topic. It treats submitted links as input strings. |
| LifeBridge | Official source registry, sourced instructions, and draft communications. It resolves reporting topics to guidance and owns source review. |
| AccessAI | Language detection and display text transformation. Core retains the canonical facts, source links, and risk classification. |

Core resolves ownership from the authenticated subject on every request and uses `404` for missing and out-of-scope resources. Service calls receive an audience-scoped workload credential. Tokens for browser users have no authority at internal endpoints. The issuer, session renewal, and service credential provisioning are identity design work. Keep `/internal/v1/` private in gateway configuration.

## Workflow lifecycle

- Accept new jobs durably before returning `202` and `Location`. Persist the normalized input fingerprint with the subject, operation, and idempotency key for 24 hours. Repeating the same request returns the original resource. Different input under that key produces `409`.
- Workers move jobs from `queued` to `running` and then to `succeeded`, `partial`, or `failed`. A durable execution lease should let another worker reclaim interrupted work. Checkpoint completed steps and use bounded retries for transient failures within the workflow deadline. Preserve completed results across restart. Downstream steps that lack required inputs are skipped with a safe outcome code.
- A `partial` result has usable output and names its limitations. A `failed` request has no usable result. Workflow history records which capability ran and how it ended. Core marks unsuccessful localization as partial when a result remains useful in another language and declares the actual language returned.
- The result builder preserves typed findings, source references, amounts, dates, and risk classifications. Validate protected values when merging AccessAI output and keep the original text if validation fails.

## Cases, uploads, and deletion

- The client can start a case from owned evidence or from a usable completed workflow. One workflow can be linked to one case. Core copies its planned actions as incomplete and links the workflow's accessible evidence unless the client supplied a document list. Core assigns a case revision and increments it after each accepted update. A stale revision returns `409`. Opaque cursors are scoped to the subject and filter and break timestamp ties by ID.
- Initial draft limits are 10 MiB per PDF, PNG, or JPEG, 20 PDF pages, three uploads per request, and 20 evidence links per case. Reject unsupported formats or encrypted PDFs with the contract error. Code must also bound decoded image size and processing time.
- Deletion returns `202` after the tombstone or equivalent authorization change is committed. Dependent results become inaccessible immediately. Cleanup can retry asynchronously. Suppress late results derived from removed data. Where a result cannot be safely separated from removed data, remove the entire dependent result.
- Deleting a document removes its links to all owned cases and workflows. Deleting a case removes its case-scoped state and results plus uploads exclusively kept by that case. Independently retained uploads or data used by another case or workflow stay available. Unlinking evidence alone leaves the underlying upload available.
- Storage choice, encryption, retention windows, backup expiry, cross-provider retention, and execution deadlines require decisions before real user data enters the platform.
