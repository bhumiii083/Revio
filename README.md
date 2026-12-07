# Revio — code review with receipts

Revio is a Spring Boot microservices platform for code review. Beyond the usual submit → review → approve flow, it
**measures how much of a change a reviewer actually looked at** and issues a **signed, tamper-evident receipt** for every
review decision.

## What makes it different

**Review Receipts (Feature A).** When a reviewer opens a submission, Revio freezes the diff into a *review session*.
The frontend reports how long each hunk was visible. A hunk counts as *viewed* once dwell time reaches
`min(20 s, 1.5 s + 250 ms × changed lines)`. Default approval policy: at least **80 %** line-weighted coverage **and**
every hunk with risk ≥ 70 viewed — otherwise the reviewer must give an `overrideReason` (≥ 20 chars), which is recorded.
Each decision produces a receipt: canonical JSON → SHA-256 → chained to the previous receipt → signed with Ed25519.
Anyone can verify a receipt at `GET /receipts/{id}/verify` without logging in.

*Honest limit:* dwell time is a proxy for attention, not proof of understanding. Dwell is clamped to wall-clock × 3 + 5 s
and 30 s per event to make trivial gaming harder.

**Dependency/risk-ordered review (Feature D).** Files are ordered so that what a change *depends on* is reviewed first
(heuristic import analysis + Kahn's algorithm), with rule-based risk (0–100, with reasons) as the tie-break.
Modes: `DEPENDENCY` (default), `RISK`, `ALPHABETICAL` via `?order=`.

**AI-assisted disclosure.** Submissions declare whether AI tools were used (tool + verification notes required).
Bot reviewers (`actorType=BOT`) are recorded and receipted but never decide a submission's status.

## Architecture

| Module | Port | Purpose |
|---|---|---|
| `revio-common` | – | Shared security (JWT, filter chain, method security), error format, JSON helper |
| `revio-discovery-server` | 8761 | Eureka |
| `revio-api-gateway` | 9000 | Single entry point; validates JWT too |
| `revio-auth-service` | 9004 | Users, login, refresh tokens |
| `revio-review-service` | 9005 | Submissions, sessions, coverage, reviews, GitHub |
| `revio-receipt-service` | 9006 | Signing + hash chain + verification |
| `revio-frontend` | 3000 | React + Vite techno UI (talks only to the gateway) |

Security is identical everywhere because every service imports `revio-common`: stateless JWT, CSRF off, everything
authenticated except an explicit `revio.security.public-paths` allow-list, `@PreAuthorize` on controllers, JSON 401/403.
Service-to-service calls (review → receipt) use a 60-second `SERVICE` JWT that users can never obtain.

## Run it

```bash
cp .env.example .env     # then edit: JWT_SECRET (32+ chars), passwords, BOOTSTRAP_ADMIN_*, GITHUB_*
docker compose up --build
```
Gateway: http://localhost:9000. Swagger per service: `/swagger-ui.html`.
Without Docker: start MySQL, set `JWT_SECRET` (+ `DB_PASSWORD`), then `mvn clean verify` and run each module
(`discovery → auth → receipt → review → gateway`).

Requires Java 17+, Maven 3.9+.

## Environment variables

`JWT_SECRET` (required, no default), `DB_URL/DB_USERNAME/DB_PASSWORD`, `BOOTSTRAP_ADMIN_EMAIL/PASSWORD/NAME`,
`CORS_ALLOWED_ORIGINS`, `GITHUB_TOKEN`, `GITHUB_WEBHOOK_SECRET`, `GITHUB_DEFAULT_BASE_BRANCH`, `GITHUB_PUBLISH_STATUS`,
`GITHUB_VERIFY_ON_SUBMIT`, `FRONTEND_BASE_URL`, `RECEIPT_SIGNING_PRIVATE_KEY/PUBLIC_KEY` (else a key file is generated
at `./data/receipt-signing-key.properties` — back it up, and never commit it), `COVERAGE_MIN_PCT`, `COVERAGE_HIGH_RISK`.

## API (via gateway)

| Area | Endpoints |
|---|---|
| Auth (public) | `POST /auth/register` (DEVELOPER/REVIEWER only), `/auth/login`, `/auth/refresh`, `/auth/logout` |
| Auth (login) | `GET /auth/me`, `POST /auth/change-password`, `PUT /users/me`, `GET /users/{id}` |
| Admin | `GET/POST /users`, `PUT /users/{id}/role`, `PUT /users/{id}/enabled`, `GET /admin/logs`, `GET /receipts/admin/chain-verify` |
| Submissions | `POST /submissions`, `GET /submissions/my`, `GET /submissions` (queue), `GET /submissions/{id}`, `POST /submissions/{id}/resubmit` |
| Sessions | `POST /review-sessions?order=`, `GET /review-sessions/{id}`, `GET …/coverage`, `POST …/events`, `POST …/comments` |
| Reviews | `POST /reviews/{submissionId}`, `GET /reviews/my`, `GET /reviews/{submissionId}`, `POST/GET /comments/{reviewId}` |
| Receipts | `GET /receipts/public-key` (public), `GET /receipts/{id}/verify` (public), `GET /receipts/{id}`, `GET /receipts?submissionId=` |
| GitHub | `POST /github/webhook` (HMAC-signed, public) |

## GitHub integration

1. **Submit by branch/PR.** Give `githubUrl` + `branchName` (+ optional `baseBranch`, `pullRequestNumber`). Revio resolves
   the head to an exact commit SHA and fetches the `base...head` diff from the GitHub API using `GITHUB_TOKEN`
   (needs `repo` read + `repo:status` write). Or skip GitHub and paste `diffText`.
2. **Commit status.** Revio posts `revio/review` on the commit: `pending` when submitted/under review, `success` on
   approval, `failure` on rejection/changes requested. Mark it required in branch protection and GitHub will block merges
   that Revio hasn't approved.
3. **Webhook.** Add a repo webhook → `https://<your-host>/github/webhook`, content type `application/json`, secret =
   `GITHUB_WEBHOOK_SECRET`, events: Pushes + Pull requests. Signatures (`X-Hub-Signature-256`) are verified.
   A new push to a reviewed branch marks open sessions `STALE` and sends an approved submission back to `PENDING`,
   because an approval only covers the exact commit that was reviewed.

## Security fixes vs. the original repo

Self-registration as ADMIN blocked (admin comes from bootstrap env); the fake login in review-service removed; identity
only from the JWT (never from request bodies); public audit POST removed; hardcoded secrets/DB password replaced by env;
refresh tokens are hashed, rotated, with reuse detection; login lockout (5 failures / 15 min); generic login errors;
consistent 401/403 JSON. **The secrets that were committed to the original repo must be treated as leaked — rotate them.**

## Tests

`mvn clean verify`. Pure-logic tests (diff parser, risk/order, coverage policy, hash chain/signatures, JSON) and H2-backed
Spring integration tests for auth, review and receipt flows.
