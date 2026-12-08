# AUREON API contracts

These contracts cover implemented local readiness, identity, and PaperPilot preview routes, along with drafts for the saved workflow, case, evidence, and remaining domain routes.

| Audience | Contract | Scope |
| --- | --- | --- |
| Browser through Gateway | [Core](core-api.yaml) | Local identity and previews, plus draft workflows, evidence uploads, cases, and deletion |
| Core workload | [PaperPilot](paperpilot-api.yaml) | Redacted document analysis with page evidence |
| Core workload | [ScamShield](scamshield-api.yaml) | Fraud indicators, uncertainty, and verification steps |
| Core workload | [LifeBridge](lifebridge-api.yaml) | Cited guidance, reporting pathways, and complaint drafts |
| Core workload | [AccessAI](accessai-api.yaml) | Language detection, translation, and simplification |

[Shared definitions](common.yaml) cover identifiers, media types, language, document evidence, and problem responses. Protected public operations require a user token. The private capability APIs require a Core workload token for the receiving service. See the [workflow and ownership decision](../docs/decisions/0002-api-boundaries.md) and the [local identity design](../docs/decisions/0003-core-identity-and-database.md).

Validate the entry points and their shared references from the repository root.

```powershell
npx.cmd --yes @redocly/cli@2.87.0 lint --extends minimal contracts/core-api.yaml contracts/paperpilot-api.yaml contracts/scamshield-api.yaml contracts/lifebridge-api.yaml contracts/accessai-api.yaml
```
