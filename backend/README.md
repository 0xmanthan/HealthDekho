# HealthDekho Backend

Spring Boot 3.5.7 / Java 21 REST API for the HealthDekho insurance management system.

## Prerequisites

- JDK 21 or newer (the build targets `release 21`; JDK 17 will not compile it). On this machine the VS Code terminal defaults to the `JavaSE-27` profile. That works because the pom pins Lombok 1.18.48. Boot's default 1.18.42 fails on JDK 26+ with `ExceptionInInitializerError: ...EndPosTable`
- PostgreSQL (this machine runs PostgreSQL 18 on port **5434**)
- No Maven install needed: use the wrapper (`mvnw.cmd`)

## One-time setup

1. Create the database, and a separate one for the integration tests:

   ```powershell
   & "C:\Program Files\PostgreSQL\18\bin\psql.exe" -h localhost -p 5434 -U postgres -c "CREATE DATABASE healthdekho;"
   & "C:\Program Files\PostgreSQL\18\bin\psql.exe" -h localhost -p 5434 -U postgres -c "CREATE DATABASE healthdekho_test;"
   ```

   Tests run with the profiles `dev,test` and use `healthdekho_test` (override with `TEST_DB_URL`, `TEST_DB_USERNAME`, `TEST_DB_PASSWORD`; the username and password fall back to `DB_USERNAME` / `DB_PASSWORD`). Every test rolls back.

2. Copy `local.properties.example` to `local.properties` and fill in `DB_PASSWORD`. For AI recommendations, also set your AWS details (see below). `local.properties` is git-ignored. You can also set the same names as environment variables instead.

## Run

```powershell
.\mvnw.cmd spring-boot:run
```

The tables are the team's shared schema: `src/main/resources/schema.sql` and its sample data `data.sql` (same files as the shared RDS; they are the source of truth and the entities follow them). Both scripts are idempotent. The default `dev` profile runs them on every start (`spring.sql.init.mode=always`); the base config and the `prod` profile never do, because the production database is shared.

Login: there are no per-user passwords. Every customer logs in with their email and one shared password, `APP_SHARED_PASSWORD` (dev default `Dekho@Dev2026`). Emails listed in `STAFF_EMAILS` (comma-separated; dev default `staff.desk@example.com`) log in as staff and can only use policy search. Sample customers (from `data.sql`): `rahul@gmail.com`, `priya@gmail.com`, `amit@gmail.com` (one policy each), `neha@gmail.com`, `vikas@gmail.com` (none).

## Local AI on the VM (llama.cpp)

Bedrock can't be reached from the company VM, so for local testing a small model runs on the VM itself through llama.cpp's OpenAI-compatible `llama-server`. The deployed app keeps using Bedrock.

1. Download llama.cpp and the model (PowerShell):

   ```powershell
   mkdir C:\llama -Force; cd C:\llama
   $a = (irm "https://api.github.com/repos/ggml-org/llama.cpp/releases?per_page=30").assets | ? name -like "llama-*-bin-win-cpu-x64.zip" | select -First 1
   iwr $a.browser_download_url -OutFile llama.zip; Expand-Archive llama.zip . -Force
   curl.exe -L -o qwen.gguf https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/qwen2.5-1.5b-instruct-q4_k_m.gguf
   ```

2. Start it and keep the window open (ready at `server is listening on http://127.0.0.1:11434`):

   ```powershell
   cd C:\llama; .\llama-server.exe -m .\qwen.gguf --alias qwen2.5-1.5b --port 11434 -c 2048 -t $env:NUMBER_OF_PROCESSORS
   ```

   `--alias` makes the server report the model as `qwen2.5-1.5b`, which is what gets stored in `ai_model`.

3. Add `AI_PROVIDER=openai` to `backend/local.properties` and start the backend. The first answer can take a minute. Remove the line to go back to Bedrock. `LOCAL_AI_BASE_URL` and `LOCAL_AI_MODEL` change the server address and model name.

| Error | Fix |
|---|---|
| `llama-server.exe is not recognized` | Type `.\` in front (PowerShell) |
| 503 and `Connection refused` in the log | The llama window from step 2 isn't running |
| `Read timed out` | The VM is slow; wait, or raise `spring.http.client.read-timeout` |

A 1.5B model is good enough to check the wiring, not the quality of the advice.

## Serving the web app from the jar

`mvnw -Pbundle-frontend package` packs `../frontend/dist` into the jar (run `npm run build` in `frontend/` first, with `VITE_BASE_PATH` set to the same sub-path as `APP_BASE_PATH`). The jar then serves the React app and the API from one origin. Page paths that are not files (`/dashboard`, `/payments`, ...) get `index.html` so React Router can handle them; `/api/...` and missing files stay 404. Pages need no token; every `/api` endpoint except login still does. `deploy/build-beanstalk.ps1` does all of this.

## API

Authentication is a stateless JWT. Call `POST /api/auth/login`, then send `Authorization: Bearer <accessToken>` on every other request. Tokens last 60 minutes. Errors always come back as `{status, error, message, path, fieldErrors?}`.

| Method | Path | FR | Notes |
|---|---|---|---|
| POST | `/api/auth/login` | FR-1 | Body `{email, password}`. The email must belong to a customer (or `STAFF_EMAILS`) and the password must equal `APP_SHARED_PASSWORD`. 401 `Invalid email or password.` on failure. The profile has `role` CUSTOMER or STAFF; staff get 403 on every endpoint except `/api/auth/me` and `/api/policy-search` |
| GET | `/api/auth/me` | FR-1 | Logged-in customer's profile |
| GET | `/api/dashboard/policies` | FR-1 | Logged-in customer's registered policies |
| GET | `/api/dashboard/available-products` | FR-1 | Active products the customer hasn't registered. `productId` feeds Register |
| GET | `/api/policies/registration-preview?productId=&startDate=` | FR-3 | Pre-filled form with server-computed maturity date, number of installments and total premium. `eligible=false` plus a reason when the entry age doesn't fit |
| POST | `/api/policies` | FR-3 | Body `{productId, startDate?, recommendationItemId?}`. 201 with the new policy number. 422 on a business-rule failure (duplicate, age, past start date) |

| GET | `/api/policies/{policyNumber}` | FR-4 | Policy search: details plus totals paid, penalty and outstanding as of today. Another customer's policy returns 404 |
| GET | `/api/policies/{policyNumber}/installments` | FR-4 | Premium schedule: status, grace end date, the penalty if paid today, outstanding amount and `payable` |
| POST | `/api/policies/{policyNumber}/payments` | FR-4 | Body `{installmentIds[], amountPaid, paymentMethod}`. 201 with one receipt per installment |
| GET | `/api/policies/{policyNumber}/payments` | FR-4 | Payment history, in payment-date order |

| GET | `/api/policy-search?policyNumber=` / `?customerName=&page=&size=` / `?policyNumber=&dateOfBirth=` | FR-5 | Paged results `{content, page, size, totalElements, totalPages, message?}` with `remainingPremium` as of today. Any other combination of criteria returns 400 |

| POST | `/api/recommendations` | FR-2 | Body: at least one of `{dateOfBirth, insuranceGoals, preferredTermMonths, preferredPolicyType}`. 201 with ranked items. Each `recommendationItemId` feeds `POST /api/policies`. 503 if the AI is unavailable |
| GET | `/api/recommendations` | FR-2 | The customer's 10 most recent recommendation requests with their items. Rows saved with the same `created_at` form one request |

FR-2 notes:
- Before the AI is called, candidates are fixed by deterministic rules: active products the customer doesn't hold and whose entry age fits. Age is calculated from the date of birth given (or the profile's) with `java.time`.
- The AI (Spring AI `ChatClient` with structured JSON output) only ranks the candidates, gives each a suitability, and writes a reason. It never sees the customer's name or email.
- What the AI returns is validated. Unknown or ineligible product codes, duplicates and invalid suitabilities are dropped. The list is capped at `healthdekho.ai.max-recommendations` and re-ranked. Premiums and terms in the response come from the database.
- If the AI fails, the response is 503 and nothing is saved. No database transaction is held open during the AI call.
- Each recommended product is one row in `policy_recommendations` (the shared table): customer, product, age, reason, suitability (`HIGH`/`MEDIUM`/`LOW` in `suitability_description`) and model name (`ai_model`). `customer_goal` holds the goals plus any preferred type and term. Rows of one request share `created_at`; their id order is the rank. A recommendation shows as selected once the customer holds that product. When no product fits, nothing is saved.
- Rows written by other apps on the shared database may carry free text as suitability; they are shown without a suitability badge.
- The model is **Claude on Amazon Bedrock**, called through Spring AI's Bedrock Converse integration. A live call needs AWS credentials with `bedrock:InvokeModel` permission and access to the model in the chosen region (on Beanstalk: the instance role). For local testing, `AI_PROVIDER=openai` switches to llama.cpp (see below). The tests stub the model, so they need no AWS access.

FR-5 notes:
- Search covers **all customers' policies**, as the spec describes (name search, pagination for large result sets). Any logged-in user can use it. To limit it to staff, add a role check on `PolicySearchController`.
- Policy identifier match is exact and case-insensitive. Name match is partial and case-insensitive, needs at least 2 characters, and treats `%` and `_` literally.
- Page size defaults to 10, is capped at 50 (`healthdekho.search.max-page-size`), and the request is rejected above 100.

FR-4 rules:
- The payment date is always the server's date. The amount is applied oldest installment first, and the last one reached may be part-paid.
- Paying after the grace end date adds a 10% penalty on the premium still unpaid. It's applied once per installment and recorded on the payment row.
- A payment is refused (422) if it exceeds the outstanding amount of the selected installments, includes an installment that's already paid or selected twice, doesn't reach every selected installment, gives an installment that is getting a late penalty no more than that penalty (the ledger needs a positive premium part), or is made on a policy that isn't active or is already fully paid. Nothing is written when a payment is refused.
- Status as of today: `PAID`, `PENDING`, `PARTIALLY_PAID`, or `OVERDUE` (unpaid after the grace period).
- Policy status: the shared schema stores only `ACTIVE`, `LAPSED` or `MATURED`. The API shows `FULLY_PAID` for an active policy whose every installment is paid; that is worked out from the installments, never stored.
- Each payment row stores `premium_paid` and `penalty_paid` (the penalty applied with that payment). The policy row is locked while a payment is recorded. Transaction references (`TXN-HD-000004…`) and receipt numbers with the same serial (`REC-HD-000004…`) come from a serialized generator.

FR-3 rules, all calculated on the server:
- Start date defaults to today and can't be in the past. Maturity date = start + term − 1 day.
- Entry age is the customer's age on the start date and must be within the product's min/max.
- Total premium = premium × (term ÷ months per installment), using `BigDecimal` rounded to 2 decimal places.
- Installment *n* is due at start + (n−1) × period. Grace period ends 1 month after each due date (`healthdekho.payment.grace-period-months`).
- Policy numbers are `HDP-<year>-<0001…>`. A Postgres advisory lock serializes registrations, so numbers and duplicate checks can't race.
- Terms are stored in years (`policy_term_years`); the API and calculations use months (years × 12).

The customer is always taken from the token, never from request parameters.

## Layout

| Package | Purpose |
|---|---|
| `entity`, `entity.enums` | JPA entities (never returned from controllers) |
| `repository` | Spring Data JPA repositories |
| `dto` | Java `record` request/response types |
| `service` | Business rules, calculations, transactions |
| `controller` | REST endpoints |
| `ai` | Spring AI integration |

## Configuration

| Property / env var | Default | Notes |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5434/healthdekho` | |
| `DB_USERNAME` / `DB_PASSWORD` | `postgres` / empty | |
| `JWT_SECRET` | dev profile has a dev-only key | **Required in prod**, at least 32 characters. Startup fails without it |
| `APP_SHARED_PASSWORD` | dev profile: `Dekho@Dev2026` | **Required in prod**. The one login password for every user. Startup fails without it |
| `STAFF_EMAILS` | dev profile: `staff.desk@example.com` | Comma-separated staff logins (policy search only) |
| `APP_BASE_PATH` | empty (root) | Sub-path for the whole app, e.g. `/c4` behind the shared CloudFront. Must match the frontend build's `VITE_BASE_PATH` (`/c4/`) |
| `SECRET_NAME` | none | prod only: AWS Secrets Manager secret with the database credentials, read with the instance role. Keys `SPRING_DATASOURCE_URL`/`_USERNAME`/`_PASSWORD`, or the standard RDS format (`host`, `port`, `dbname`, `username`, `password`) |
| `AWS_REGION` | `us-east-1` | Bedrock region where the model is enabled |
| `AWS_ACCESS_KEY_ID` / `AWS_SECRET_ACCESS_KEY` (+ `AWS_SESSION_TOKEN`) | empty | Leave empty to use the AWS default credential chain (`aws configure` / `aws sso login` profile, or an IAM role). Until credentials work, AI calls return 503 and the rest of the app still works |
| `BEDROCK_MODEL_ID` | `anthropic.claude-opus-5-5` | Use an inference-profile ID instead if your account requires one |
| `healthdekho.payment.grace-period-months` | `1` | FR-4 grace period |
| `healthdekho.payment.late-penalty-rate` | `0.10` | FR-4 late penalty |

## Schema notes

- The schema is the shared team schema (`schema.sql`). Hibernate runs with `ddl-auto=validate`, so entity/table mismatches fail fast at startup.
- `UNIQUE (customer_id, product_id)` on `customer_policies` enforces the duplicate-registration rule.
- `premium_payments` is append-only in the app (`@Immutable`); the shared schema has no trigger for it.
- `insurance_claims` exists in the shared schema but is not used by this app.
- `created_at` columns are `TIMESTAMP` without time zone, set from the connection's time zone, so Hibernate does not convert timestamps (no `hibernate.jdbc.time_zone`).
