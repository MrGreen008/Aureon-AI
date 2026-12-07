# 0003. Core identity and database

**Date** 8 December 2026

Days 3 and 4 deliver local account creation, login, and profile access. Core owns account records and signs access tokens. The gateway exposes only the explicit identity routes and verifies tokens before forwarding profile requests. Core verifies them again and looks up the account by the signed subject. [Core API](../../contracts/core-api.yaml)

## Persistence

| Area | Owner and storage |
| --- | --- |
| Accounts | Core owns the `accounts` table. Its first Flyway migration creates a UUID primary key, unique normalized email, BCrypt hash, and creation timestamp. A PostgreSQL uniqueness constraint resolves concurrent signup attempts. |
| Evidence | Core will own upload metadata and case links. Store file bytes outside the account database when an evidence storage backend is selected. |
| Workflows | Core will own workflow state, idempotency records, operation history, and derived results. |
| Cases | Core will own case revisions and action state. Account IDs will scope queries and identify resource owners. |
| Source registry | LifeBridge will own verified sources in its own storage if persistence is needed. |

The PostgreSQL bootstrap creates `aureon_core` and its service login only where missing. It applies the configured login password, removes public connection rights on the Core database, and works against the existing Day 1 volume. The bootstrap uses administrative credentials. Core receives only the service credentials and applies its own migrations when it starts. Evidence, workflows, and cases remain logical designs until their implementation milestones.

## Local identity flow

- Signup normalizes the email to lowercase, hashes the password with BCrypt, and returns the account profile. Login uses the same error for a validly formatted unknown email and a wrong password. Passwords must have at least 12 characters and fit BCrypt's 72-byte UTF-8 limit.
- Core issues RS256 access tokens valid for 15 minutes. The API uses bearer headers, and the frontend can call the routes through its own origin. The gateway reads verification keys over the private Core connection. Core's current signing key is local to its process, so a restart requires a fresh login while accounts persist in PostgreSQL.
- Email verification, refresh and revocation, credential recovery, rate limits, and durable signing keys are follow-up requirements before public deployment. Domain service credentials are separate from user tokens and belong to the first service-integration milestone.
