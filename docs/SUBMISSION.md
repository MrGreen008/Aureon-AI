# Demo and submission handoff

## Demo walkthrough

Start the [runnable candidate](RELEASE.md#run-the-release-candidate). Use the synthetic documents from the [volunteer kit](VALIDATION.md#volunteer-checks). The application shows the overview mode when a live model produced it. Use the [live-model evaluation](RELEASE.md#live-model-evaluation) first when recording a model-assisted demonstration.

| Segment | Show | Explain |
| --- | --- | --- |
| Suspicious offer | Upload the job offer and enter the sample Marathi prompt. Show the localized overview, high-risk warning, salary and fee on page 1, and the cited official reporting channel. | AUREON combines document extraction, structural warning indicators, sourced guidance, and an overview in the requested language. |
| Refund on mobile | Upload the invoice and PNG, open the complaint draft, save the case, and complete one action. | The user keeps the evidence, reviews the draft, and chooses whether to send it. |
| Rental terms | Upload the rental document. Show rent, deposit, notice, lock-in, and the questions under **What to verify**. | Page references help the user compare each finding with the original agreement. |
| Engineering evidence | Show [AGENTS.md](../AGENTS.md), the coverage summary, and the completed CI run for the candidate. | Codex helped plan the milestones, implement the service boundaries, diagnose evaluation failures, and automate checks. |

To capture repeatable browser clips, install the frontend dependencies and Chromium, then run the existing scenarios with recording enabled. The clips contain synthetic data and have no narration.

```sh
cd frontend
npm ci
npx playwright install chromium
AUREON_RECORD_DEMO=1 npx playwright test e2e/workspace.spec.ts --output test-results/demo
```

In PowerShell, set `$env:AUREON_RECORD_DEMO = '1'` on its own line and use `npx.cmd`.

## Submission fields

| Form field | Entry |
| --- | --- |
| Project title | AUREON AI — Understand. Protect. Empower. |
| Repository | Public repository with source, commit history, tests, and `AGENTS.md`. [AUREON AI on GitHub](https://github.com/MrGreen008/Aureon-AI) |
| Evidence pack | Use the candidate commit's permalink to [the evidence pack index](../codex-evidence/README.md). |
| Runnable release | Use `https://github.com/MrGreen008/Aureon-AI/archive/<verified-commit>.zip`. The included README gives the one-command startup. |
| Name, email, Codex account email, and workshop date | The entrant supplies these in the form. Confirm the deadline using the actual workshop date. |

The form asks for a solo project, a public repository, the evidence pack, and a runnable release or live URL. The submission window is one month from the workshop date. [Official challenge](https://www.geeksforgeeks.org/build-with-codex-access-code) · [Submission form](https://docs.google.com/forms/d/e/1FAIpQLScmhNGybHj5MBDIqfYy_u_bZWBR7xec9_VbiInaSVbRYESVjg/viewform)
