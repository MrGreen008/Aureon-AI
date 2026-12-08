# Day 2 product validation notes

Desk research on 8 December 2026 reviewed public capabilities and reporting workflows. The observations below are design inputs. Volunteer feedback and usability measurements are pending.

## Existing workflows

| Reference | Observed capability | Implication for AUREON |
| --- | --- | --- |
| Adobe Acrobat AI Assistant | Readers can ask questions about PDFs and follow citations to the supporting content. [Adobe Help](https://helpx.adobe.com/acrobat/desktop/use-acrobat-ai/generative-ai-features/ai-get-answers.html) | Retain page references through extraction and localization so the user can verify a clause or amount. |
| National Consumer Helpline | The service supports grievance registration and status tracking. [Department of Consumer Affairs](https://consumerhelpline.gov.in/public/) | In the refund flow, cite the official resource, let the user review the escalation draft, and keep local case progress distinct from official status. |
| National Cyber Crime Reporting Portal | The government portal supports cybercrime complaint submission and tracking. [Portal FAQ](https://www.cybercrime.gov.in/webform/FAQ.aspx) | An explanation can link to an appropriate official channel after LifeBridge verifies relevance. Keep submission under user control. |
| Google Cloud Translation | Its documented supported languages include English, Hindi, and Marathi. [Language support](https://docs.cloud.google.com/translate/docs/languages) | Test natural Marathi and Hindi with preserved dates, amounts, page references, and uncertainty. The comparison leaves provider selection open. |

## Volunteer checks

Use synthetic inputs and 5–10 volunteers. Ask what the user would do next in their own words. Capture task completion, misunderstood wording, and whether the supporting evidence and next step were visible. Give each volunteer a synthetic account on a locally hosted test instance and use a mix of mobile and desktop. Facilitate the session in the participant's preferred supported language, recording the language and device rather than names or contact details.

To generate the four synthetic attachments with the existing browser tooling, run from the repository root after installing Chromium and the frontend dependencies.

```sh
node frontend/demo-fixtures.mjs
```

The attachments are written to `target/demo-fixtures`. Use **Guided analysis** and give participants the goal before showing them the controls.

| Scenario | What to observe |
| --- | --- |
| Marathi job offer | Upload `job-offer.pdf` with `मला नोकरीच्या ऑफरसाठी आगाऊ पैसे मागितले. हे योग्य आहे का?`. Can the volunteer explain the payment red flag, find the relevant PDF page, and identify one verification step? |
| Refund dispute | Upload `invoice.pdf` and `refund-rejection.png`. Can the volunteer find the transaction evidence, identify where the draft will be reviewed, and mark a saved case action complete? |
| Rental agreement | Upload `rental-agreement.pdf`. Can the volunteer find the quoted rent, deposit, and notice period and formulate a question using the checklist? |

Record one row per scenario. Use **independent**, **with help**, or **blocked** for completion and quote only anonymized, consented feedback. Report the count at each completion level with the main blocker and any retest result.

| Participant code | Device / width | Language | Scenario | Completion | Evidence page located | Next step identified | Time | Observation / retest |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
