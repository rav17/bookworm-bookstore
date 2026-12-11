# Solution Plan — Book Worm E-Bookstore (Capstone)

**Status**: APPROVED v0.2 — decisions recorded in §4 | **Date**: 2026-11-28
**Implementation reconciliation**: 2026-12-02 (F-001 T091; documentation update, not a new roadmap approval).
**Source**: the original course slide deck retained locally under `requirements/` (slides 1–12, including the architecture slide and wireframes on slides 4–10). The original deck is excluded from publication; redistribution permission has not been established.
**Companion**: [engineering-standards.md](./engineering-standards.md) (best practices, with sources)
**Governance**: [constitution v1.1.0](../.specify/memory/constitution.md). This is a roadmap that feeds `/speckit-specify`; it is **not** a Spec Kit `plan.md` and replaces no approval gate.

## 1. What the brief asks for

Build the **backend of an online bookstore** ("Book Worm") with an agentic IDE, demonstrating AI-assisted development (slide 2).

| Brief item | Source |
|---|---|
| Customer journey: login → browse by category/brand → product with tentative delivery date → basket → address → pay (credit/debit/…) → confirmation; order history with Buy Again; recommendations; gift points; cancel within 48 h | slide 3, 6–10 |
| Domains: Member, Store, Catalog, Order, Payment, Shipping | slide 4 |
| Tech: **PostgreSQL**, **Spring Boot**, **OpenAPI** spec, AI-generated backend and tests, local deployment (cloud optional) | slide 11, 12 |
| Workflow: analyse wireframes → data model (**manual**) → OpenAPI → Spring Boot → configure DB → run → test endpoints → PR on personal GitHub (manager access) → recorded video | slide 11, 12 |

## 2. Requirements register (traceability seed for `/speckit-specify`)

Priority is a proposal: **M** = MVP happy path, **S** = should, **C** = could/stretch. "Slide" is the source; "WF" is a wireframe-only item not in the slide's feature text.

| ID | Requirement | Slide | Pri |
|---|---|---|---|
| MEM-01 | Guest can browse without logging in | 4 | M |
| MEM-02 | Registered user can log in and out | 3, 4 | M |
| MEM-03 | Roles and entitlements (e.g. guest, customer, admin) | 4 | M |
| MEM-04 | Saved delivery addresses; "use saved address" at checkout | 8, WF | S |
| STO-01..03 | Admin: create stores, catalogs, store policies | 4 | C |
| CAT-01 | Browse by category (20 categories on the wireframe) | 3, 6 | M |
| CAT-02 | Browse by brand (wireframe shows publisher, no brand filter) | 3, 6 | S |
| CAT-03 | Search plus filters (language, format, price range) and sort | 6 WF | M |
| CAT-04 | Product detail: title, authors, description, format, genres, price, language, rating, copies sold, publisher, author bio | 3, WF | M |
| CAT-05 | Product tagged with tentative delivery date | 3 | M |
| CAT-06 | Related products (up-sell / cross-sell) | 3, 4, 6 | S |
| CAT-07 | Browse catalog by entitlement | 4 | C |
| CAT-08 | Home sections: Recommended for You, Bestsellers this Month, New Launches | WF | S |
| CAT-09 | Recommendations from order history | 3, 4, 7 | C |
| CAT-10 | "Buy Again" from order history | 3, 6 | S |
| CRT-01 | Add products to basket | 3 | M |
| CRT-02 | Change quantity; remove; cart badge count | WF | M |
| CRT-03 | Totals: price, tax, delivery charges, discount, total | 7, 8 WF | M |
| CRT-04 | Apply coupon | 4, WF | S |
| CRT-05 | Redeem gift points | 3, 8 | C |
| ORD-01 | Create/modify order, checkout with selected address | 3, 4 | M |
| ORD-02 | Confirm order | 4 | M |
| ORD-03 | Order history ("My Orders") | 4, 6 | M |
| ORD-04 | Cancel order within 48 hours | 3 | S |
| ORD-05 | Return order | 4 | C |
| PAY-01 | Pay through a gateway | 4, 9 | M |
| PAY-02 | Methods: credit card, debit card, UPI, wallet | 9 WF | M (card) / S (others) |
| PAY-03 | Payment confirmation and purchase-success response listing purchased items | 4, 10 | M |
| PAY-04 | Refund (needed by cancel/return) | 4 | S |
| PAY-05 | Gift and wallet balances | 4 | C |
| SHP-01 | Shipping rate calculation | 4 | S |
| SHP-02 | Approximate delivery time (feeds CAT-05) | 4 | S |
| SHP-03 | Return shipment | 4 | C |
| ENG-01..03 | Reviews/ratings, wishlist, "My Writers" (in wireframe nav and detail page, not in slide text) | WF | C |
| DEL-01 | Data model from wireframes — **manual step** | 11, 12 | M |
| DEL-02 | OpenAPI spec | 11, 12 | M |
| DEL-03 | Spring Boot backend (controllers, services, repositories, entities) | 12 | M |
| DEL-04 | PostgreSQL via `application.properties` (port, app name) | 12 | M |
| DEL-05 | AI-augmented test cases | 11 | M |
| DEL-06 | Run locally (`mvn clean install`, `mvn spring-boot:run`); cloud deploy optional | 11, 12 | M |
| DEL-07 | Test every endpoint/verb (Insomnia or browser) and confirm data in DB | 12 | M |
| DEL-08 | PR on personal GitHub with API documentation; manager access | 11, 12 | M |
| DEL-09 | Recorded video of the steps | 11 | M |
| DEL-10 | UI via vibe coding ("AI augmentation on UI") — React SPA, required (D-1) | 11 | M |

## 3. Source inconsistencies and gaps (recorded, not silently resolved)

| # | Observation | Handling |
|---|---|---|
| O-1 | Database is PostgreSQL (slides 11, 12 step 6) but step 4 says "MySQL/H2". | PostgreSQL wins; tests use PostgreSQL Testcontainers, not H2. |
| O-2 | Checkout totals reconcile (149 + 359 = 508; 508 + 62 − 100 = 470), but the payment screen shows ₹580. | Wireframe error. Payable amount is always computed by the server. |
| O-3 | Tax ₹62 on ₹508 (≈12.2%) has no stated rule; coupon/gift-point rules, delivery-charge rule, and how the "tentative delivery date" is derived (same date on every book) are unspecified. | Needs D-6; defaults proposed below. |
| O-4 | Slide 2 says "backend solution"; slide 11 lists UI vibe coding. | Decision D-1. |
| O-5 | Slide 11 makes the data model a **manual** step. | The draft in §6.3 is a proposal for you to review and own, not an AI deliverable. |
| O-6 | Payment wireframe collects card number, CVV and expiry. | Never persisted or logged; API takes a gateway token (D-7). |
| O-7 | The review box shows "0/100". | Assume a 100-character cap (confirm). |
| O-8 | `./mvn` in step 7 is a typo. | Use `mvn` or the Maven Wrapper (`mvnw`). |
| O-9 | "Browse catalog by entitlement" and "brand" have no definition. | Treat as Could (CAT-07) and map brand to publisher (CAT-02) unless told otherwise. |
| O-10 | Brief names IBM Bob / AWS Kiro and the "ICA Agent" for tests; we use Copilot + Spec Kit. | Decision D-2 (the brief says "such as", so another IDE looks acceptable, but confirm). |
| O-11 | Wireframe items outside the slide feature text: wishlist, My Writers, reviews. | Kept as Could (ENG-*). |

## 4. Decisions needed (recommended default in bold)

The recommendations below are the historical input to the 2026-11-28 gate. The recorded outcomes and the approved F-001 specification govern implementation; alternatives in this table are not automatic fallbacks.

| ID | Decision | Recommendation |
|---|---|---|
| D-1 | Is the React UI in scope? | **Backend first; UI after the backend MVP journey.** Slide 2 says backend; slide 11 lists UI. (Outcome below: UI is required.) |
| D-2 | Is Copilot + Spec Kit acceptable instead of IBM Bob/Kiro, and what stands in for the ICA test agent? | **Confirm with your manager/SME on Slack**; use a Copilot test-generation agent, with human review of outputs. |
| D-3 | Session mechanism | **Server session cookie with `csrf.spa()`**: fewer custom security parts, trivial logout revocation, natural guest carts. Alternative: stateless JWT + refresh. See standards §5.1. |
| D-4 | Stack versions | **Spring Boot 4.1.3 (or 4.2.0), Java 25 LTS (fallback 21), PostgreSQL 18, Maven Wrapper**, OpenAPI 3.1.x. 4.2.0 is the newest GA and is brand new; springdoc is not yet in Initializr for it. |
| D-5 | Can guests check out? What does "entitlement" mean? | **Guests browse and keep a session cart; checkout requires login.** Entitlement = authorities per role. |
| D-6 | Pricing rules (tax, delivery fee, coupons, gift points, 48 h window start) | **Configurable rules**: tax rate in config, free delivery above a threshold, percentage/fixed coupons with one-use-per-account, gift points 1 point = ₹1, window starts at order confirmation. All to be confirmed in `/speckit-clarify`. |
| D-7 | Payment handling | **`PaymentGateway` port + mock adapter; API receives a token, never PAN/CVV.** |
| D-8 | Version control | **`git init`, private GitHub repo, manager as collaborator.** CLAUDE.md requires this to be agreed first; nothing is initialised until you approve. |
| D-9 | Constitution amendment v1.1.0 | **Adopt Java/Spring Boot/PostgreSQL/OpenAPI (from the brief) and reference [engineering-standards.md](./engineering-standards.md) as the Constitution Check.** The constitution currently mandates no stack. |

### Recorded outcomes (2026-11-28, from the plan approval gate)

| ID | Outcome | Follow-up still needed |
|---|---|---|
| D-1 | **Backend and React UI are both required.** Backend stays first; F-009 (UI) is now mandatory, not optional. | — |
| D-2 | Accepted recommendation: Copilot + Spec Kit, Copilot test-generation agent standing in for the ICA agent. | **You** confirm with your manager/SME through the appropriate internal channel; I cannot do this. |
| D-3 | **Server session cookie + CSRF (`csrf.spa()`)**. | — |
| D-4 | **Spring Boot 4.1.3, Java 25 LTS, PostgreSQL 18, Maven Wrapper, OpenAPI 3.1.x.** | Generator, validator and module tooling now run on Java 25 (S-1, S-3, S-4). No Java fallback was taken; a runtime change would require the specification/constitution approval process. |
| D-5 | **Guests browse and keep a session cart; checkout requires login.** Entitlement = authorities per role. | — |
| D-6 | Accepted as working defaults (configurable tax rate, free delivery above a threshold, one-use-per-account coupons, 1 point = ₹1, 48 h window from confirmation). | Confirm each in F-004 `/speckit-clarify`. |
| D-7 | **`PaymentGateway` port + mock adapter; API receives a token, never PAN/CVV.** | — |
| D-8 | Updated by explicit user approval, 2026-12-03: public `rav17/bookworm-bookstore`, local commits and push to `main`, repository-local GitHub noreply identity. | T101 supersedes both the earlier private-repository direction and T100's prohibition for this delivery. Public visibility, default branch, matching local/remote commit, and committed contract were verified. PR creation and collaborator invitations require separate approval. |
| D-9 | Approved and **applied 2026-11-28**: constitution v1.1.0 adopting the stack and referencing the standards (Appendix A). | Done. |

## 5. Environment baseline (observed 2026-11-28)

| Tool | Status |
|---|---|
| Java / `javac` / `mvn` | **Not found** (no `JAVA_HOME`, no JDK under standard locations) |
| PostgreSQL / `psql` | **Not found** |
| Docker / container runtime | **Not found** (needed for Testcontainers; Podman chosen instead of Docker Desktop, see below) |
| Node 24.14.1, npm 11.11.0, git, gh, python 3.11, graphify, specify 1.0.7, winget 1.29 | Present |
| Git repository, `specs/`, `.specify/feature.json`, `graphify-out/` | None yet |

This is the historical pre-install baseline, not the current state. The M0 results and F-001 status below supersede it.

**winget probe (read-only, 2026-11-28)** — current session is **not elevated**; WSL is present and a hypervisor is active.

| Need | winget ID | Version found | Note |
|---|---|---|---|
| JDK 25 LTS | `EclipseAdoptium.Temurin.25.JDK` | 25.0.5.102 | Fallback `EclipseAdoptium.Temurin.21.JDK` 21.0.13.102 |
| PostgreSQL 18 | `PostgreSQL.PostgreSQL.18` | 18.7-2 | Installs a Windows service; asks for a `postgres` superuser password (we choose it, never commit it) |
| Docker Desktop (superseded by Podman) | `Docker.DockerDesktop` | 4.100.1 | Not used; kept for reference |
| Maven | `Apache.Maven` — **not in winget** | n/a | Not needed: Spring Initializr ships the Maven Wrapper (`mvnw`), which downloads Maven itself |

Docker Desktop is replaced by **Podman** at the user's request (2026-11-28); `winget` ID `RedHat.Podman` 5.8.10 was found. The Windows Testcontainers connection is still unverified (S-7); confirm its Docker-compatible socket rather than assuming a pipe path. Disable Ryuk only if its failure is demonstrated and cleanup is addressed. An external local PostgreSQL 18 test database is an opt-in fallback requiring separate approval, not an automatic replacement for the disposable-container requirement.

**M0 execution status (2026-11-28)**

| Item | Result |
|---|---|
| Constitution v1.1.0 (Principle VI, Governance sentence) | **Applied**; templates and agent files checked, no drift (plan template defers to the constitution) |
| `git init` (local only, `.gitignore` added, no commits, no remote) | **Done** |
| Temurin JDK 25 | **Installed** — `openjdk version "25.0.5.1" 2026-11-17 LTS` (`C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot`) |
| PostgreSQL 18 | **Failed — `Insufficient Disk Space`** (installer log). C: had 0.16 GB free; the installer left a partial ~955 MB tree in `C:\Program Files\PostgreSQL\18` that needs an elevated delete. No service was registered. |
| Podman | **Not installed** — blocked by the same disk shortage (a Podman machine VM needs several GB) |

### F-001 implementation status (reconciled 2026-12-02; scan update 2026-12-03)

F-001 is **implemented and published; final reviewer acceptance is not recorded**. The authoritative evidence and remaining work are in [tasks.md](../specs/001-platform-foundation/tasks.md); spike commands, outcomes and fallbacks are in [spikes.md](../specs/001-platform-foundation/spikes.md). The [feature plan](../specs/001-platform-foundation/plan.md#plan-changes-recorded-after-task-generation) records the implementation refinements and their approval history.

- **Build and contract:** Maven Wrapper 3.9.16, Boot 4.1.3 and Java 25 are working. S-1 and S-4 passed for the current restricted OpenAPI 3.1.0 contract. Only `GET /api/v1/health` is contracted; business APIs below are future scope. Generated `PlatformApi` and `ErrorCode` are reused, not duplicated.
- **Security and errors:** S-2 and S-5.2/S-5.3 passed. Security handlers write through the shared problem writer; one customized CORS filter avoids Spring's plain-text rejection response. S-9 standardized firewall and servlet error-dispatch failures. The US4 gate accepted Tomcat's pre-application HTML 400 exception and the additive `NOT_ACCEPTABLE` code for 406; the contract remains version 0.1.0.
- **Boundaries:** S-3 passed with Modulith 2.1.3 and ArchUnit 1.4.2's core artifact. Six closed business modules plus open `platform` and `contract` are detected. The module API is compile-scoped; architecture tools are test-scoped. The US6 gate accepted this implementation and its JUnit-compatible artifact choice.
- **Configuration:** S-5.1 passed after adding the required-settings environment post-processor. T090 observed missing-settings and refused-connection startup failures without echoing its sentinel password. These are not evidence of successful database startup or of every credential-failure path.
- **Migrations and schema:** S-6 passed in focused T073..T076 PostgreSQL tests: Flyway 12.4.0, runtime `clean-disabled`, V1 history, Flyway validation failures, Hibernate schema validation, and failed-V2 rollback/retry were verified. T078 passed on 2026-12-02 against a fresh `bookworm` database in an isolated disposable PostgreSQL 18.7 container: first start applied V1, second start applied nothing, and scratch-only checksum tampering failed startup naming version 1. No pre-existing database or container was changed. S-8 passed its browser/CSP verification. S-5.4 passed in T031 and T037; T037 also confirmed the documented startup command works without a JVM timezone override after the application sets UTC before Spring starts. S-7 passed on 2026-12-02: after approved removal of the exact stale AF_UNIX endpoint and one Podman restart, both pipes connected; Surefire's UTC timezone setting resolved PostgreSQL 18's rejection of `Asia/Calcutta`; the test verified two distinct PostgreSQL 18.7 databases and their cleanup. The pre-existing PostgreSQL 15 container remained unchanged and Ryuk cleaned up task containers.
- **Runbook and delivery:** the [runbook](./runbook.md) is complete (T090). The final T085 reruns passed twice (270 tests, 0 failures/errors/skips; under 55 seconds each) with profile paths redacted from retained logs; T086's seven fault injections failed for their expected reasons; T089 reached health 200 from a clean copy in 71.850 s; T092 completed the final drift and traceability review. T094's final Gitleaks and pattern scans passed SC-008. The opt-in NVD scan passed (T095); T097 verified malformed, missing, and permission-denied contract failures, and owner/reviewer confirmation is recorded (T099). Under the user's later public-publication approval, T101 verified the committed contract in public [rav17/bookworm-bookstore](https://github.com/rav17/bookworm-bookstore) on `main`, satisfying FR-009. The staged snapshot and outgoing history contained only two reviewed test-sentinel findings; managed hooks reported no secrets. No PR, reviewer invitation, CI setup, or deployment was performed.

Recorded historical full-build baselines were 248 tests with 1 intentional skip, then 263 tests with 2 user-approved intentional skips. The final T085 runs supersede those counts: 270 tests, 0 failures/errors/skips. The protected-operation sweeps remain vacuous in F-001 because the only contracted operation is public; fixtures verify denial behavior. T086 fault injection passed. Verification and publication do not substitute for final reviewer acceptance.

## 6. Target solution

### 6.1 Architecture

Modular monolith (one Spring Boot deployable), package-by-feature, contract-first. Microservices are rejected: capstone scale, one team, one database, and slide 12 describes a single project with controllers/services/repositories/entities.

```text
api/openapi.yaml                      # single source of truth (OpenAPI 3.1.x)
backend/
  pom.xml                             # Boot parent, openapi-generator, Flyway, Dependency-Check
  src/main/java/com/bookworm/
    platform/                         # security, errors, health, correlation, configuration, Clock
    contract/                         # declaration only; interfaces/DTOs generated under target/
    member/   store/   catalog/   order/   payment/   shipping/
      (business areas empty in F-001; later features add their internal packages)
  src/main/resources/db/migration/    # Flyway V1__… (forward-only)
  src/test/java/…                     # unit, slice, Testcontainers, security, concurrency
frontend/                             # React 19 + TypeScript + Vite SPA (D-1: required)
docs/                                 # this plan, standards, runbook, API guide
specs/NNN-feature/                    # Spec Kit artifacts
```

Current boundary rules: callers use a closed business module's root-package API, never its internal sub-packages; no module cycles. `platform` and `contract` are the agreed open-module exceptions. Spring Modulith **and** ArchUnit enforce these boundaries and the controller, injection, time and logging rules (S-3). Future cart/engagement placement, idempotency, audit and external-provider ports belong to their feature plans; they are not implemented in F-001. Details and six package examples: [runbook section 7](./runbook.md#7-add-or-fill-a-feature-area-fr-018).

### 6.2 Key behaviours

- **Order lifecycle**: `PENDING_PAYMENT → CONFIRMED → SHIPPED → DELIVERED`; `CONFIRMED → CANCELLED → REFUND_PENDING → REFUNDED` (within 48 h, server clock); `DELIVERED → RETURN_REQUESTED → RETURNED`. Illegal transitions are rejected in the domain model.
- **Checkout**: the client sends book ids, quantities, address id, coupon code and an `Idempotency-Key`; the server computes price, tax, delivery, discount and total, reserves stock atomically, then charges through the gateway port.
- **Recommendations**: Bestsellers (sales count), New Launches (publication date), Recommended (same categories/authors as past orders; falls back to bestsellers for new users), Related (shared category/author).

### 6.3 Draft data model (for you to review — slide 11 marks this step manual)

```mermaid
erDiagram
  APP_USER ||--o{ ADDRESS : has
  APP_USER }o--o{ ROLE : granted
  APP_USER ||--o{ CART : owns
  APP_USER ||--o{ ORDERS : places
  APP_USER ||--o{ REVIEW : writes
  APP_USER ||--o{ WISHLIST_ITEM : saves
  APP_USER }o--o{ AUTHOR : follows
  STORE ||--o{ CATALOG : has
  CATALOG ||--o{ BOOK : lists
  PUBLISHER ||--o{ BOOK : publishes
  BOOK }o--o{ AUTHOR : written_by
  BOOK }o--o{ CATEGORY : tagged
  BOOK ||--|| BOOK_STOCK : stocked_as
  BOOK ||--o{ REVIEW : receives
  CART ||--o{ CART_ITEM : contains
  ORDERS ||--o{ ORDER_ITEM : contains
  ORDERS ||--o{ ORDER_STATUS_HISTORY : tracks
  ORDERS }o--|| ADDRESS : ships_to
  ORDERS ||--o{ PAYMENT : paid_by
  PAYMENT ||--o{ REFUND : may_have
  ORDERS ||--o{ SHIPMENT : fulfilled_by
  COUPON ||--o{ COUPON_REDEMPTION : used_in
  APP_USER ||--o{ POINTS_LEDGER : earns
  APP_USER ||--o{ WALLET_LEDGER : holds
```

Rules: UUID ids for user-owned records; money as `NUMERIC(12,2)` + currency (INR); `CHECK` constraints on price/stock; unique `(coupon_id, user_id)` redemption; FK columns indexed; order lines snapshot title and price at purchase time.

### 6.4 API surface (illustrative future scope; each feature extends the contract)

F-001 authors only the health operation and shared problem schemas in [api/openapi.yaml](../api/openapi.yaml). Proposed later `/api/v1/` operations: `auth/{register,login,logout}`, `me`, `me/addresses`, `categories`, `books` (search/filter/sort/page), `books/{id}`, `books/{id}/related`, `home`, `cart`, `cart/items`, `checkout/quote`, `orders` (`POST` with `Idempotency-Key`, `GET`), `orders/{id}`, `orders/{id}/cancel`, `orders/{id}/returns`, `orders/{id}/payments`, `shipping/estimate`, plus admin `stores`, `catalogs`, `books`, `coupons`.

## 7. Delivery roadmap

Each feature runs the full Spec Kit lifecycle with its own approval gates: specify → clarify → **gate** → plan → **gate** → tasks → analyze → **gate** → implement → converge (repeat until `Converged`). Every feature's Constitution Check is the [standards checklist](./engineering-standards.md#10-ai-codegen-checklist-paste-into-prompts-also-the-constitution-check-for-each-plan).

| Milestone | Scope | Requirements | Exit evidence |
|---|---|---|---|
| **M0 Foundation** (no feature) | Approve decisions D-1…D-9; install JDK, Maven Wrapper, PostgreSQL 18 and Podman; amend constitution; agree repo; you review the data model; baseline check of the toolchain | DEL-01 | `java -version`, `.\mvnw.cmd -v`, `psql --version` outputs; constitution v1.1.0 |
| **F-001 Platform foundation** | Spring Boot skeleton, package layout, Flyway baseline, Problem Details, security baseline, Testcontainers harness, OpenAPI skeleton + generator wired, architecture tests, health endpoint | DEL-02..04, DEL-06 | `.\mvnw.cmd clean verify` green with the required database checks; app starts against PostgreSQL; remaining acceptance evidence in F-001 tasks |
| **F-002 Member & access** | Register/login/logout, session or token per D-3, roles and authorities, guest access, saved addresses | MEM-01..04 | 401/403/cross-user tests; password hashing test |
| **F-003 Catalogue & discovery** | Categories, books, authors, publishers, stock, search/filter/sort/paging, product detail, delivery-date tag, related books, home sections (non-personalised) | CAT-01..06, CAT-08 | Contract tests per endpoint; query-plan check on search |
| **F-004 Cart & pricing** | Cart (guest + user), quantities, server-side pricing: tax, delivery charge, coupon, gift points | CRT-01..05 | Pricing unit tests with the wireframe numbers (508/62/100/470) |
| **F-005 Orders** | Order placement with idempotency, atomic stock reservation, status machine, history, Buy Again | ORD-01..03, CAT-10 | Concurrency test: stock never negative; duplicate key creates one order |
| **F-006 Payments** | `PaymentGateway` port, mock adapter, methods, confirmation payload, refund | PAY-01..04 | No PAN/CVV in DB or logs (test + grep); double-submit charges once |
| **F-007 Cancel, return & shipping** | 48 h cancel + refund, returns, shipping rate/ETA, return shipment | ORD-04, ORD-05, SHP-01..03 | Cancel at 47:59 vs 48:01 using a fixed `Clock` |
| **F-008 Personalisation & engagement** | Order-history recommendations, reviews, wishlist, My Writers, entitlement-based catalog | CAT-07, CAT-09, ENG-01..03 | Recommendation fallback test |
| **F-009 Frontend** (required, D-1) | React 19 + TypeScript + Vite SPA over a client generated from `api/openapi.yaml`; starts after F-006 for the MVP journey (browse, cart, address, payment, confirmation, order history); screens for F-007/F-008 added as those APIs land | DEL-10 | Playwright purchase-journey run with axe scan |
| **F-010 Delivery** | AI test-agent run and review, security review, README + runbook, endpoint test collection, PR, demo video | DEL-05, 07..09 | Test/coverage report, PR link, video |
| **F-012 Member recommendations UI** | CAT-09 member-only recommendations route, ordered read-only list, accessible request states, and identity isolation | CAT-09 | Accepted: 160 frontend tests, 5 filtered Playwright tests, and 3 recommendation integration tests; see [F-012 verification](../specs/012-member-recommendations-ui/quickstart.md). Published in [PR #1](https://github.com/rav17/bookworm-bookstore/pull/1), merged to `main` by @rav17 on 2026-12-11 (`9530e4f`); no reviewer approval or comments were recorded. |

**MVP slice (bounded first delivery):** M0 + F-001 → F-006 gives the full backend happy path: login → browse → cart → checkout → pay (mock) → confirmation, with order history. F-009 then puts the UI on that journey. F-007, F-008 and the remaining UI screens are increments.

Why this order: each feature depends only on earlier ones (cart needs catalogue; orders need cart + member; payments attach to orders). F-005 and F-006 are split so each gate reviews one concern; they can be reviewed together if you prefer.

## 8. Quality gates and verification

- Each acceptance criterion maps to task ids and test assertions in the feature's `tasks.md` verification table (CLAUDE.md); actual commands and results are recorded; unrun checks are listed as "not run".
- Per-feature gate: `.\mvnw.cmd clean verify` (unit, slice, Testcontainers), architecture tests, OpenAPI validation and the standards checklist. F-001's approved supply-chain refinement makes Dependency-Check opt-in via `-Psecurity-scan` with `NVD_API_KEY`; it has not run, and the default build is not a vulnerability-scan pass.
- Security gate per feature: BOLA test for every user-owned resource, mass-assignment test for every write endpoint, log scan for card data.
- AI-usage evidence for the manager/video: keep a short log per feature (prompt intent, what the AI produced, what you changed and why). AI-generated tests are reviewed by a human before being counted.
- After each code change run `graphify update .` (constitution tooling rule).

## 9. Risks

| Risk | Impact | Mitigation |
|---|---|---|
| PostgreSQL/Podman prerequisites still unresolved | Real database tests and healthy startup are unverified, despite passing database-free builds | Check disk space and obtain installation approval; prove S-7 before dependent tasks. An external-database fallback needs separate approval |
| Spring Boot 4.x is a major break; most online samples target Boot 3 | Wrong APIs, compile errors | Pin versions; standards §9; verify against Boot 4 docs |
| openapi-generator 3.1 support is beta | New schema constructs may fail even though S-1/S-4 passed | Keep the verified subset and pinned configuration; test contract extensions. No OpenAPI downgrade was needed |
| Business rules (tax, coupons, points) are unspecified | Rework | Clarify in F-004 `/speckit-clarify`; keep rules configurable |
| Payment screen invites storing card data | PCI exposure | D-7; tests asserting no PAN/CVV persisted or logged |
| Scope: ~10 features × 3 gates | Time | MVP slice first; optional features deferrable |
| Public repository is published; the brief's PR/reviewer-access deliverable remains separate | Repository publication alone does not satisfy human-review and PR delivery obligations | T101 verifies FR-009; obtain separate approval before creating a PR or inviting reviewers |
| IDE/agent differs from the brief | Reviewer expectation | D-2 |
| AI generates insecure/hallucinated code or weak tests | Defects | Checklist, dependency verification, human review of tests |

## 10. What approval of this plan authorises

Approval of v0.1 (received 2026-11-28) authorised only: (a) recording decisions D-1…D-9 (done, §4), (b) starting M0 — drafting the constitution amendment (itself needing approval) and proposing toolchain installs (each needing approval), and (c) running `/speckit-specify` for F-001 using §2 as input. It did **not** authorise installing software, initialising git, publishing anything, writing application code, or skipping any later gate.

## Appendix A. Constitution amendment v1.1.0 (applied 2026-11-28; historical proposal)

The proposal below was approved and applied through D-9. The [current constitution](../.specify/memory/constitution.md), not this historical wording, is authoritative. Rationale: v1.0.0 forbade stack mandates "without supporting requirements"; the capstone brief (slides 2, 11, 12) supplied them, supporting the minor version bump.

1. Add after Principle V:

   > ### VI. Capstone Stack and Engineering Standards
   >
   > The Book Worm capstone uses Java 25 LTS, Spring Boot 4.1.x, PostgreSQL 18, an OpenAPI 3.1 contract-first API, Maven Wrapper, and a React + TypeScript + Vite UI, as required by the capstone brief and approved on 2026-11-28. Every feature plan MUST pass the AI-codegen checklist in `docs/engineering-standards.md` §10 as its Constitution Check, and record any deviation with rationale. Regardless of feature, the system MUST NOT store or log card PAN/CVV, MUST compute prices and enforce authorisation server-side, and MUST keep secrets out of the repository.

2. Replace the Governance sentence "No application stack, performance target, coverage threshold, or deployment platform is mandated without a later approved requirement." with: "Apart from Principle VI, no performance target, coverage threshold, or deployment platform is mandated without a later approved requirement."
3. Set **Version** 1.1.0, **Last Amended** to the approval date; then review `plan-template.md`, `spec-template.md`, `tasks-template.md`, `CLAUDE.md` and `.github/copilot-instructions.md` for drift (sync impact report).
