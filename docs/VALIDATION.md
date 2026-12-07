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

Use synthetic inputs and 5–10 volunteers once the three workflows are executable. Ask what the user would do next in their own words. Capture task completion, misunderstood wording, and whether the supporting evidence and next step were visible.

| Scenario | What to observe |
| --- | --- |
| Marathi job offer | Can the volunteer explain the payment red flag, find the relevant PDF page, and identify one verification step? |
| Refund dispute | Can the volunteer find the transaction evidence, distinguish an email draft from a submitted complaint, and mark an action complete? |
| Rental agreement | Can the volunteer find the quoted rent, deposit, and notice period and formulate a question using the checklist? |
