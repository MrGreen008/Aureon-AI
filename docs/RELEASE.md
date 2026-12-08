# Final release verification

Set 3 is the final milestone in the [roadmap](../PLANS.md#remaining-work-in-three-sets). The development branch is the handoff for owner-led promotion to QA.

## Repeatable checks

Run the [foundation checks](../PLANS.md#foundation-verification), then run `node tests/release-evaluation.mjs` while the Compose stack is up. The evaluation uses 50 synthetic routing prompts, scores warning indicators on 20 of those prompts, and checks 10 expected fields and their page references across three native PDFs. The script enforces the 90% routing target. Its latency samples include the workflow polling interval. Warning labels describe cues in the synthetic input.

The Playwright suite covers the guided refund flow at 360 px and the Marathi offer and rental flows at 1440 px. The automated workflow also runs the API smoke suites and contract validation.

## Local results on December 9, 2026

| Check | Result |
| --- | --- |
| Routing | 40/50 before the rule fixes, 50/50 on the same prompts after the fixes |
| Warning indicators | All 14 positive and 6 negative fixtures matched the expected labels after the rules were updated |
| Native PDF extraction | 10/10 expected fields with matching page references |
| Text workflow latency | 590 ms median and 838 ms at the 95th percentile on local Compose |
| Verification suites | 10 Maven tests, frontend lint and build, five API contracts, four API smoke suites, and four Chromium browser tests passed |

## Release items still open

| Item | Evidence needed |
| --- | --- |
| Live model and language evaluation | Run with the approved live provider and review Hindi and Marathi output quality and source preservation. The default stack uses reviewed guidance and tests the optional provider against a synthetic HTTP service. |
| Broader release measurements | Evaluate an independent routing and warning sample, measure scoped backend coverage, and benchmark representative scanned documents. The local synthetic baseline provides a regression check. |
| Volunteer validation | Record outcomes from the planned 5–10 volunteers using synthetic evidence. [Volunteer scenarios](VALIDATION.md#volunteer-checks) |
| Release and submission | Complete the owner's QA promotion, verify the runnable release or live deployment, prepare the demo and submission evidence, and confirm the workshop cutoff. |
