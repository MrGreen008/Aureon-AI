# Final release verification

Set 3 is the final milestone in the [roadmap](../PLANS.md#remaining-work-in-three-sets). The candidate is a runnable local Compose release. The development branch is the handoff for owner-led promotion to QA.

## Run the release candidate

Extract the source archive for the tested commit or check out that commit. With Docker and the Compose plugin running, open the extracted directory and start the stack.

```sh
docker compose up --build --wait
```

Open [the dashboard](http://127.0.0.1:3000) and create a local account to run the [demo](SUBMISSION.md#demo-walkthrough). Use synthetic files. The build pulls its dependencies on first startup. Docker publishes the frontend and gateway to loopback. The database and domain services stay on the Compose network. `docker compose down` stops the stack and retains its database volume. Use a separate Compose project name and free ports 3000 and 8080 to verify a fresh volume without touching existing demo data.

## Repeatable checks

Run the [foundation checks](../PLANS.md#foundation-verification), then run `node tests/release-evaluation.mjs` and `node tests/release-evaluation.mjs --holdout` while the Compose stack is up. Each 50-prompt set scores routing, and the offer and fraud subsets score warning cues. The holdout uses distinct prompts frozen before its first measurement. Subsequent runs of that same sample measure regressions after fixes. The script also checks ten fields and their page references across three native PDFs. It enforces 90% routing, complete extraction of those fields, and the 10-second text and 60-second document limits. The text samples include workflow polling.

The Playwright suite covers the guided refund flow at 360 px and the Marathi offer and rental flows at 1440 px. It also checks larger text, keyboard interaction, reflow, and scoped OCR accuracy and timing for PNG, JPEG, and image-only PDF. The API smoke suite can stop ScamShield temporarily with `--check-outage` on an isolated stack and verify that evidence and guidance survive and a subsequent request recovers. GitHub Actions runs these checks and uploads the coverage report.

### Backend coverage

Use the [CI workflow](../.github/workflows/foundation.yml) as the command sequence. The Maven `release-coverage` profile downloads the JaCoCo tools with `-N -Prelease-coverage validate`. `node tests/release-coverage.mjs prepare` writes a Compose override. Set `COMPOSE_FILE` to `docker-compose.yml:target/release-coverage/compose.json` on Unix or `docker-compose.yml;target/release-coverage/compose.json` on Windows before starting the isolated stack. After API and browser checks finish, `node tests/release-coverage.mjs report` stops the five instrumented services and reports against the exact container class files. It enforces 80% aggregate business-service line coverage, publishes branch coverage separately, and excludes application bootstrap, security wiring, and the gateway. Authentication, account isolation and route restrictions are verified through the smoke suites. Run `docker compose down` to finish the isolated run.

### Live-model evaluation

For an approved OpenAI-compatible provider, put the API base URL, model name and any required token in a local `.env` using the settings in [`.env.example`](../.env.example). Restart AccessAI with `docker compose up --build --wait accessai`, then run `node tests/release-evaluation.mjs --live-model`. The script uses a synthetic offer in all three languages. It verifies that recognized language, warning level, official citation, amounts, and page references persist through the model-assisted overview and fails if any language uses reviewed fallback. Review the emitted overviews with a fluent speaker for meaning, clarity, and preservation of the advice to pause, verify independently, and keep the original. Record provider, model, and reviewer findings without copying any credentials. AccessAI sends reviewed guidance and a target language to the provider.

## Previous regression results on December 9, 2026

| Check | Result |
| --- | --- |
| Routing | 40/50 before the rule fixes, 50/50 on the same prompts after the fixes |
| Warning indicators | All 14 positive and 6 negative fixtures matched the expected labels after the rules were updated |
| Native PDF extraction | 10/10 expected fields with matching page references |
| Text workflow latency | 590 ms median and 838 ms at the 95th percentile on local Compose |
| Verification suites | 10 Maven tests, frontend lint and build, five API contracts, four API smoke suites, and four Chromium browser tests passed |

## Set 3 release evaluation on December 9, 2026

These measurements use the isolated local Compose stack with synthetic data. OCR covers clean English fixtures and reports extraction separately from native PDFs.

| Check | Result |
| --- | --- |
| Regression routing and warning cues | 50/50 routes and 20/20 warning classifications |
| First holdout run and retest | Routing improved from 45/50 to 50/50. Warning precision improved from 90.9% to 100%, recall from 83.3% to 100%, and false negatives from 2 to 0. These figures are from the same holdout before and after fixes. |
| Native PDF extraction | 10/10 fields and page references, including employer and salary on the same line. The slowest native PDF preview was 39 ms across both text runs. |
| Scanned extraction | 6/6 fields and page references across PNG, JPEG, and image-only PDF. Browser-observed times were 1.45, 0.89, and 0.89 seconds. |
| Text workflow time | 589–592 ms median, 665–842 ms at the 95th percentile, and 895 ms maximum over both samples. |
| Cross-service and ownership checks | ScamShield outage returned a partial result with evidence and official guidance. A new request completed after restart. Concurrent case creation with one idempotency key returned the same case. A second account could neither update nor delete it. |
| Business-service coverage | 880/979 lines (**89.89%**) and 458/679 branches (**67.45%**) through the running services. |
| Build and responsive UX | 10 Maven tests, frontend lint and build, five OpenAPI contracts, four API smoke suites, and four Chromium tests passed. The production npm audit reported zero advisories. |

## Acceptance dependencies

| Item | Evidence needed |
| --- | --- |
| Live model and language evaluation | An approved model endpoint and a fluent review of the Hindi and Marathi overviews. The default stack uses reviewed guidance and exercises the optional provider against a synthetic HTTP service in tests. |
| Volunteer validation | Outcomes from the planned 5–10 volunteers using synthetic evidence. [Volunteer kit](VALIDATION.md#volunteer-checks) |
| Release and submission | Owner-led QA promotion and submission using the workshop date and entrant details. [Submission handoff](SUBMISSION.md) |
