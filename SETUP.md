# Revio — setup, verification, and the three "do these first" steps

## 0. How the frontend "connects to MySQL"

It doesn't — on purpose. The browser must never talk to a database (anyone could open dev tools, read the credentials
and dump your data). The chain is:

```
Browser (React, :3000)  →  API gateway (:9000)  →  auth / review / receipt services  →  MySQL (3 databases)
```
Every page you click reads and writes MySQL *through* the services, which check your JWT first. To look inside MySQL
yourself: `docker compose exec mysql mysql -uroot -p` then `SHOW DATABASES; USE revio_review_db; SELECT id,title,status FROM submissions;`

## 1. First-time setup (Docker, recommended)

Prerequisites: Docker Desktop (or Docker + compose plugin). Nothing else is required.

```bash
cd Revio-main
cp .env.example .env
# generate secrets (Mac/Linux/Git-Bash):
openssl rand -base64 48      # -> JWT_SECRET
openssl rand -base64 24      # -> MYSQL_ROOT_PASSWORD, and again for MYSQL_PASSWORD
openssl rand -hex 32         # -> GITHUB_WEBHOOK_SECRET (only if using GitHub)
# edit .env: paste those, set BOOTSTRAP_ADMIN_EMAIL / BOOTSTRAP_ADMIN_PASSWORD
docker compose up --build    # first build takes several minutes
```
Open http://localhost:3000.

## 2. Verify the whole stack (in this order)

1. **Containers healthy:** `docker compose ps` → mysql, discovery, auth-service, receipt-service, review-service,
   api-gateway, frontend all "running". Eureka: http://localhost:8761 lists auth, review, receipt (gateway too).
2. **Gateway alive:** `curl http://localhost:9000/auth/me` → must return **401 JSON** (not a connection error, not 200).
   401 proves the gateway is up *and* security is on.
3. **Login as admin** at http://localhost:3000 with your bootstrap admin. Admin console → Users should list you.
4. **Register** a Developer and a Reviewer (use two browsers or a private window). Try to register as ADMIN via
   `curl -X POST localhost:9000/auth/register -H 'Content-Type: application/json' -d '{"name":"x","email":"x@x.com","password":"Passw0rd1","role":"ADMIN"}'`
   → must be **403**.
5. **Submit** as Developer using "Paste a diff" (any `git diff` output).
6. **Review** as Reviewer: Open review session. Try "Submit review → Approve" immediately → the UI demands an
   override reason (coverage policy working). Scroll through the hunks until they turn green; coverage reaches ≥80%;
   approve.
7. **Receipt:** the submission page shows a "⛓ receipt" button. Open it → **VALID** with four green checks. (If it says
   "receipt pending", the receipt service was busy; it retries every 30 s.)
8. **Tamper test (the fun one):**
   `docker compose exec mysql mysql -uroot -p revio_receipt_db -e "UPDATE receipts SET payload_json=REPLACE(payload_json,'APPROVED','REJECTED') WHERE seq=1;"`
   Reload the receipt page → **INVALID**; Admin → Receipt chain → "CHAIN BROKEN, first failure at #1".
9. **Tests:** `mvn clean verify` (Java 17+, Maven) runs all backend tests. Frontend: `cd revio-frontend && npm install && npm run build`.

### Running without Docker (dev)
MySQL running locally; `export JWT_SECRET=...  DB_PASSWORD=...`; `mvn clean install`; start in order
discovery → auth → receipt → review → gateway (`mvn -pl <module> spring-boot:run`). Frontend: `cd revio-frontend && npm install && npm run dev` (http://localhost:3000, uses `.env`'s `VITE_API_URL`).

### Troubleshooting
- Frontend says "Cannot reach the API" → gateway not up, or `PUBLIC_API_URL`/`VITE_API_URL` wrong. Rebuild the frontend after changing it (`docker compose up --build frontend`).
- Browser console CORS error → add your frontend origin to `CORS_ALLOWED_ORIGINS` in `.env`, restart.
- A service restarts in a loop → `docker compose logs <service>`; most common: `JWT_SECRET` missing/too short, or MySQL not ready yet (it retries).
- GitHub submissions fail → `GITHUB_TOKEN` missing, no access to the repo, or wrong branch name.

---

# The three "do these first" steps — what, why, how

## 1) Rotate the old JWT secret and DB password

**Why.** Your original repo had the JWT signing secret and the MySQL password written in `application.properties`.
Git remembers everything: even though the new code reads them from environment variables, the old values are still in
the history of any repo/zip that was ever shared, pushed to GitHub, or shown to someone. A JWT secret is the key that
*signs* login tokens. Anyone holding the old one can forge a token for any user — including ADMIN — on any server that
still uses it. A leaked DB password lets anyone who can reach that database read or change everything.
Rotating = replacing the secret so the leaked value becomes useless. Deleting the file later does **not** help.

**How.**
1. Generate fresh values (don't reuse anything from the old repo): `openssl rand -base64 48` for `JWT_SECRET`;
   `openssl rand -base64 24` for each DB password.
2. Put them in `.env` (never commit it — `.gitignore` already excludes it).
3. If you had a MySQL data volume created with the old password, the new `MYSQL_PASSWORD` will not apply to it. For a dev
   machine, simplest is `docker compose down -v` (this **deletes** the dev data) and start again. For local non-Docker MySQL:
   `ALTER USER 'root'@'localhost' IDENTIFIED BY '<new>';`
4. If the old repo is on GitHub: make it private or delete it, and treat the old values as burned regardless.
   (Rewriting history with `git filter-repo` is optional hygiene; rotation is what actually protects you.)
5. Check: `git grep -n "password\|secret"` in the new project should show only `${ENV_VAR}` placeholders.

## 2) "All old tokens are now invalid"

**Why it happens.** A token is just a signed string. The signature is made with `JWT_SECRET`; when you change the
secret, every token signed with the old one fails verification. The new tokens also carry extra claims (role, `actor`,
`typ`) that the old tokens don't have, and refresh tokens now live in a database table (hashed) that didn't exist before.
That's a **good** thing — it is exactly what makes a stolen old token worthless.

**What you need to do.** Nothing except: log in again. If the browser shows a stale session, clear it
(DevTools → Application → Local Storage → delete `revio.tokens`) or click Logout. Don't paste any old token you shared
earlier anywhere; it can't hurt you after rotation, but there's no reason to keep it around.
**Verify:** `curl -H "Authorization: Bearer <old token>" http://localhost:9000/auth/me` → 401.

## 3) Back up the receipt signing key

**Why.** Each receipt is signed with an Ed25519 *private* key; anyone can verify using the matching *public* key, but
only the holder of the private key can create valid signatures. The service generates the key on first start and keeps it
(in `RECEIPT_SIGNING_PRIVATE_KEY` if you set it, otherwise a file in the `receipt-keys` Docker volume).
If that key is lost (volume deleted, container host rebuilt) the service would generate a *new* one: old receipts still
verify (their public key is stored in the `signing_keys` table), but you can't keep issuing from the same identity, and
you can no longer prove that the new key belongs to you. If the key is *stolen*, someone could forge receipts — so it
must be both backed up and kept secret.

**How.**
1. Simplest and best: generate it yourself once and keep it in `.env` (and in your password manager):
   `RECEIPT_SIGNING_PRIVATE_KEY` / `RECEIPT_SIGNING_PUBLIC_KEY`. (After the first run, you can copy the generated pair:
   `docker compose exec receipt-service cat /app/data/receipt-signing-key.properties` and paste the two values into `.env`.)
2. Store a copy offline: password manager, or an encrypted file on a USB drive. **Never** commit it or email it.
3. Back up the MySQL `revio_receipt_db` too (`docker compose exec mysql mysqldump -uroot -p revio_receipt_db > receipts.sql`) —
   receipts live there; the key only *signs* them.
4. Test the restore once: on a spare run, set the env keys and confirm `GET /receipts/public-key` shows the same key id.
