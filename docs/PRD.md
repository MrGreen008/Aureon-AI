# AUREON AI product requirements

Baseline 1.0 from the Day 1 product requirements and system architecture supplied on 7 December 2026. See [the open decisions](OPEN-QUESTIONS.md) for questions that affect delivery or acceptance.

## Product charter

**AUREON AI** is the provisional name. The tagline is **Understand. Protect. Empower.** The product helps people understand complicated information, recognize digital risks, and resolve everyday problems in a language they can use. It combines specialized services into one experience that takes a user from describing a problem through evidence analysis, risk assessment, next steps, and progress tracking.

India is the first market, with global expansion later. The audience includes the general public, students, job seekers, working professionals, seniors, shoppers, parents, rural users, and tenants. Representative tasks include checking suspicious offers or banking messages, interpreting employment or rental terms, finding admission requirements, navigating digital services, and escalating a denied refund. The release is one integrated product, with independently deployable services that could later become standalone products.

## Functional requirements

| ID | Requirement | Expected behavior |
| --- | --- | --- |
| FR-01 | Universal assistant | Accept a problem description, an upload, or a suspicious message and route it to the appropriate capabilities automatically. |
| FR-02 | Document intelligence | Accept PDFs, images, screenshots, and pasted text. Extract key information, explain clauses, summarize content, and generate actionable checklists. |
| FR-03 | Fraud intelligence | Analyze suspicious messages, job offers, emails, URLs, and QR codes according to release priority. Explain the evidence behind risk assessments, communicate uncertainty, and point to verification or reporting options. |
| FR-04 | Verified problem resolution | Provide actionable steps, cited official resources, complaint drafts, and appropriate escalation channels. Start with a curated India-focused source set. |
| FR-05 | Multilingual accessibility | Support English, Hindi, and Marathi. Detect input language, translate and simplify text, and provide speech input and read-aloud where supported and prioritized. |
| FR-06 | Personal case management | Let users save cases, manage supporting evidence, record completed actions, track progress, and view workflow history. |
| FR-07 | Privacy and user control | Let users delete uploaded documents and saved cases. Require explicit user control for external actions, submissions, and communications. |

## Release priorities

P0 is required for the tournament build. P1 starts when P0 is stable. P2 is post-tournament. The initial scope includes FR-07 deletion and user control alongside the service-specific P0 entries.

| Area | P0 | P1 | P2 |
| --- | --- | --- | --- |
| LifeBridge | Consumer complaint guidance, verified official knowledge base, personalized resolution plans, complaint and email drafting, case progress tracking | Workplace grievances, government scheme navigation | Automatic complaint submission, comprehensive legal knowledge engine |
| PaperPilot | PDF text extraction, image and screenshot OCR, summaries, clause extraction, dates, amounts and obligations, sensitive data redaction | Document comparison, PDF annotation | Intelligent form filling |
| ScamShield | SMS and text analysis, job offer analysis, URL structural analysis, fraud rules, AI risk explanations, official reporting guidance | QR analysis, email header analysis, external URL reputation | Real-time browser protection |
| AccessAI | English, Hindi and Marathi, language detection, simplified explanations, accessible interface, adjustable text size | Speech-to-text, text-to-speech, screenshot navigation assistance | Browser automation |
| AUREON Core | Authentication, unified dashboard, intent classification, routing, multi-service workflows, consolidated results, case management, failure handling, workflow history | Automated reminders | Personalized long-term intelligence |

## Flagship release scenarios

| Scenario | Input | End-to-end acceptance |
| --- | --- | --- |
| A. Suspicious job offer | Synthetic offer PDF requesting payment and a user question in Marathi | AccessAI detects and translates the input. PaperPilot extracts the employer, salary, and payment clause. ScamShield explains the red flags. LifeBridge supplies verification and reporting steps. Core combines the results and AccessAI simplifies the final Marathi response. |
| B. Refund dispute | Invoice and screenshot of a rejected refund request | Extract transaction details and the stated rejection, provide cited official guidance, draft an escalation email for user review, and create a trackable case with evidence. |
| C. Rental agreement | Synthetic rental agreement | Identify deposit, rent, notice, lock-in, termination and other obligations, explain them in plain language, and produce a checklist of questions to clarify. |

Demonstrate actual application workflows with real model integration. Use deterministic providers for automated tests and label test mode clearly.

## Experience and quality

- Present one accessible entry point for requests and uploads, a unified dashboard, and recent case status. Support desktop, tablet, and mobile. The proposed design uses Inter, midnight navy `#0B1220`, gold `#D7B86E`, slate `#1E293B`, and light and dark themes. Support keyboard navigation, readable contrast, text scaling, and risk indicators with text labels.
- Explain uncertainty and cite official sources for material guidance. Fraud output expresses risk and verification steps. Document explanations and jurisdiction-sensitive guidance stay within the verified scope.
- Protect user data through authentication, ownership checks, data minimization, redaction, upload and request limits, and user-directed deletion. Make service failures and partial results understandable.

| Release measure | Day 1 target |
| --- | --- |
| Flagship scenarios | 3 of 3 complete end to end |
| Intent routing | At least 90% on a labeled 50-request set |
| Languages | English, Hindi, and Marathi |
| User evaluation | 5–10 volunteers |
| Core business logic | At least 80% backend coverage |
| Release security | Zero known unresolved critical defects |
| Response times | Under 10 seconds for simple requests and under 60 seconds for typical supported documents in the test environment |
| Guidance provenance | Verified source references for material claims |
| Failure handling | A clear partial-result or failure message when a service is unavailable |
| Deployment | One documented startup command |
| Fraud and extraction quality | Report fraud precision, recall, and false negatives separately, and report field-level extraction accuracy on synthetic documents |

These are targets. Dataset rules, thresholds, and benchmark conditions are tracked in [open decisions](OPEN-QUESTIONS.md).

## Challenge deliverables

The public challenge requires a GitHub repository with commit history and `AGENTS.md`, a Codex evidence pack, and a live URL or runnable release. Scoring weights are 30% lifecycle coverage and depth, 25% Codex capability use and fit, 20% model and reasoning-effort discipline, 15% working result and engineering craft, and 10% problem worth solving and originality. The public cutoff rule is one month from the workshop date. The entrant's workshop date, eligibility, and exact cutoff are pending confirmation. [Official GeeksforGeeks × OpenAI challenge page](https://www.geeksforgeeks.org/build-with-codex-access-code)
