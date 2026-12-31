# SearchHub Catalog

Full-stack product search application — CodeWalnut engineering exercise.

**Stack:** React 19 + Bootstrap 5 · Spring Boot 3.5 · MongoDB · Maven multi-module · Java 17

---

## Quick Start

### Prerequisites

| Tool | Version |
|------|---------|
| Java | 17+ |
| Maven | 3.6+ |
| Node.js | 18+ |
| MongoDB | Running on `localhost:27017` |

Start MongoDB (Docker):
```bash
docker compose up -d
```
Or use a local MongoDB install — no auth required.

### Run

```bash
# Terminal 1 — auth service (port 8081)
mvn -pl auth-service spring-boot:run

# Terminal 2 — catalog service (port 8082)
mvn -pl catalog-service spring-boot:run

# Terminal 3 — UI (port 5173)
cd ui && npm install && npm run dev
```

Open **http://localhost:5173**

First startup seeds 50,007 products and creates indexes (~10 s for catalog service).

### Credentials

| Role | Username | Password |
|------|----------|----------|
| Viewer | `viewer` | `ViewerDemo123!` |
| Admin | `admin` | `AdminDemo123!` |

### Run Tests

```bash
mvn test
```

Both services need MongoDB running. Results: **31 tests, 0 failures** (see [Test Results](#test-results)).

---

## Architecture

```
Browser (localhost:5173)
    │
    ├── POST /api/auth/*    ──Vite proxy──▶  Auth Service    :8081
    │                                             │
    │                                        MongoDB: auth-db
    │                                        (users collection)
    │
    └── GET/PATCH /api/products/*  ──proxy──▶  Catalog Service  :8082
                                                    │
                                               MongoDB: catalog-db
                                               (products collection)
```

The Vite dev server proxies all `/api/*` requests — the browser never directly contacts 8081 or 8082.

---

## API

| Method | Path | Auth | Description |
|--------|------|------|-------------|
| `POST` | `/api/auth/login` | None | Returns JWT + role |
| `GET` | `/api/products/search` | VIEWER or ADMIN | Paginated prefix search |
| `PATCH` | `/api/products/{id}/visibility` | ADMIN only | Hide / unhide a product |

Full spec: [`docs/openapi.yaml`](docs/openapi.yaml) — importable in Postman:
```
https://raw.githubusercontent.com/deeptiOnWar/codewalnut-catalog/feature/search-api/docs/openapi.yaml
```

---

## Project Structure

```
codewalnut-catalog/
├── pom.xml                          Parent Maven POM (Spring Boot 3.5, Java 17)
├── auth-service/                    JWT issuance, BCrypt login
│   └── src/main/java/com/codewalnut/auth/
│       ├── AuthApplication.java
│       ├── AuthConfig.java          Security chain, JwtEncoder bean, user seeder
│       ├── LoginController.java     POST /api/auth/login
│       ├── TokenService.java        NimbusJwtEncoder, HS256, 30 min expiry
│       ├── GlobalExceptionHandler.java  Normalises all errors to {"error":"..."}
│       ├── UserAccount.java         MongoDB record (@Document)
│       └── UserRepository.java
├── catalog-service/                 Search, pagination, visibility
│   └── src/main/java/com/codewalnut/catalog/
│       ├── CatalogApplication.java
│       ├── config/SecurityConfig.java     NimbusJwtDecoder, role-based access
│       ├── config/CatalogConfig.java      Index creation + product seeder
│       ├── controller/CatalogController.java
│       ├── service/CatalogService.java    Search logic, validation, MongoDB queries
│       ├── exceptions/GlobalExceptionHandler.java
│       ├── model/Product.java
│       └── service/SearchResponse.java
├── ui/                              React + Bootstrap + Vite
│   └── src/
│       ├── api.js                   All HTTP calls
│       ├── auth.js                  In-memory token store
│       ├── pages/LoginPage.jsx
│       ├── pages/SearchPage.jsx
│       └── components/
│           ├── ProductTable.jsx
│           └── Pagination.jsx
├── docs/
│   ├── openapi.yaml                 OpenAPI 3.0 spec
│   ├── auth-service.md
│   ├── catalog-service.md
│   └── ui.md
└── docker-compose.yml
```

---

## Design Decisions

### Maven multi-module over Gradle
Matches the CodeWalnut greenfield scaffold exactly (Spring Boot 3.5, parent POM). Gradle was removed.

### `spring-boot-starter-oauth2-resource-server` over manual JJWT filter
Spring Security's `NimbusJwtDecoder` handles signature verification, issuer validation (`https://codewalnut-catalog`), and expiry in a single bean. This eliminates a hand-rolled `OncePerRequestFilter` and the JJWT dependency. The auth service uses `NimbusJwtEncoder` from the same library for token issuance.

### Java records for domain types
`Product`, `UserAccount`, and `SearchResponse` are records — immutable, boilerplate-free, and consistent with the greenfield scaffold style. No Lombok needed for these.

### Flat package structure
One package per service (`com.codewalnut.auth`, `com.codewalnut.catalog`) with thin sub-packages only where genuinely distinct (`config`, `controller`, `service`, `exceptions`). Avoids over-engineering for a bounded context of this size.

### Literal prefix search with `Pattern.quote`
`Pattern.quote(normalizedQ)` wraps the query in `\Q...\E` before it becomes a MongoDB regex. This means:
- `q=.*` returns zero results (not the whole catalog)
- `q=A+B` matches `a+b adapter` (literal plus, not a quantifier)
- No regex injection from user input is possible

### `q` read from raw query string
Spring's `@RequestParam` decodes `+` as a space (HTML form encoding convention). Reading `q` directly from `HttpServletRequest.getQueryString()` and percent-decoding without the `+`→space substitution preserves `A+B` as a literal plus sign (spec criterion A4).

### In-memory token storage (UI)
The token is held in two module-level JS variables — never in `localStorage` or `sessionStorage`. It cannot be read by other tabs, persisted across page refreshes, or extracted by XSS-to-storage attacks. Page refresh requires sign-in again (by design, per spec).

### `GlobalExceptionHandler` in both services
Every error response is normalised to `{"error": "..."}` regardless of which exception is thrown. Without this, `@Valid` failures and malformed JSON bodies return Spring Boot's default verbose shape (`timestamp`, `status`, `error`, `path`), which the UI does not expect.

---

## MongoDB Indexes and Performance

### Indexes created

```
{ active: 1, nameKey: 1, _id: 1 }
{ active: 1, category: 1, nameKey: 1, _id: 1 }
```

**Why two indexes?**

Every query filters `active = true`. The first index covers all searches without a category filter — MongoDB does an equality check on `active`, then a range scan on `nameKey` for the prefix, and reads `_id` from the index for deterministic ordering with no extra sort stage.

The second index covers category-filtered searches. Placing `category` before `nameKey` lets MongoDB apply the equality filter on `category` first, then range-scan only the matching `nameKey` range — fewer keys examined than if `category` were absent from the index.

A single index `{ active, nameKey, _id }` would satisfy all queries but would scan more keys for category-filtered searches because it cannot use the category equality to narrow the scan range.

### Query plan evidence

The query uses a FETCH stage because `name`, `category` and `priceCents` are projected fields that sit outside the index — an index-only (covered) scan is not possible here. MongoDB uses the compound index to resolve the `active` equality, the `nameKey` prefix range, and the sort order, then fetches the full document only for the matched entries.

An `explain('executionStats')` for the prefix + category case would confirm `indexBounds` on `active`, `category` and `nameKey`, with `totalDocsExamined` equal to `totalDocsReturned`. That output has not been committed to this repo.

### Performance benchmark

Machine: Ubuntu 20.04, 8-core, local MongoDB 7.0  
Dataset: 50,007 products  
Query: `q=item, page=0, size=20` (broad prefix — matches ~50,000 documents, paginated)  
Method: 65 sequential HTTP requests, first 5 discarded as warmup

| Metric | Result |
|--------|--------|
| min | 73 ms |
| p50 | 84 ms |
| p95 | 101 ms |
| max | 112 ms |

p95 of **101 ms** is well within the 200 ms target.

### Trade-offs and known limitations

**Exact count (`count()` before pagination)**
Every search runs two MongoDB operations: a `count()` and a `find()`. The `count()` is fast because it uses the same index, but it still traverses all matching index entries. For very broad queries (e.g. blank `q` returning all 50,007 active products), the count traverses the entire active index range. An alternative is estimated counts or cursor-based pagination, but the spec requires exact totals.

**Deep pagination (`skip()` + `limit()`)**
MongoDB must traverse `page × size` index entries before returning results. Page 1000 with size 100 means skipping 100,000 entries (capped by the spec's page ≤ 1000, size ≤ 100 limit). For this dataset and cap, this is acceptable. A keyset/cursor-based approach (`_id > lastSeenId`) would give O(1) pagination cost but is not compatible with the spec's page/size contract.

---

## Test Results

```
Tests run: 10  (auth-service)
  LoginControllerTest : 7  — A1 scenarios, 401 enumeration, blank input, no password leak
  TokenServiceTest    : 3  — claims, expiry, wrong-key rejection

Tests run: 37  (catalog-service)
  CatalogControllerTest : 24 — A2–A7: auth enforcement, fixture correctness,
                               literal search, pagination edge cases, all 400 paths,
                               encoding edge cases (q=%20, q=%zz), routing (unknown path,
                               wrong method)
  CatalogServiceTest    : 13 — validation, pagination math, normalisation, Pattern.quote,
                               unit-level

Total: 47 tests, 0 failures, 0 errors
BUILD SUCCESS
```

### What each test proves

| ID | Test | Class |
|----|------|-------|
| A1 | Correct viewer/admin login; wrong password and unknown user both 401; no password in response | `LoginControllerTest` |
| A2 | Missing token 401; expired token 401; viewer PATCH 403; admin hide/unhide 204; unknown id 404 | `CatalogControllerTest` |
| A3 | `q=" ALPHA "` + `category=TOOLS` → FIX-001, FIX-002, FIX-003 exactly, never FIX-004 | `CatalogControllerTest` |
| A4 | `q=A+B` → FIX-005 only (literal `+`); `q=.*` → 0 results (not regex) | `CatalogControllerTest` |
| A5 | `category=OFFICE` + `q=alpha` → FIX-007; invalid category `TO` → 400 | `CatalogControllerTest` |
| A6 | page=0 → FIX-001/002, total=3, totalPages=2; page=1 → FIX-003; page=2 → empty, total=3 | `CatalogControllerTest` |
| A7 | Negative page, page=1001, size=0, size=101, q>80 chars, non-numeric size → 400; no match → total=0 | `CatalogControllerTest` |
| Enc | `q=%20` (percent-encoded space) → 200; `q=%zz` (malformed escape) → 400 | `CatalogControllerTest` |
| Routing | Unknown path → 403 (security deny-all); POST to search → 405 | `CatalogControllerTest` |
| Norm | `q="  ALPHA  "` normalises to `alpha` in Mongo query | `CatalogServiceTest` |
| Regex | `Pattern.quote` wraps `\Q...\E` for `q=a+b` | `CatalogServiceTest` |
| UI-Pagination | Previous/Next disabled at ends; Next capped at page 1000; truncation notice when totalPages > 1000 | `Pagination.test.jsx` |
| UI-Encoding | `URLSearchParams` spaces become `%20` not `+`; literal `+` stays `%2B` | `api.test.js` |

Integration tests run against real MongoDB (`auth-test-db`, `catalog-test-db`) with the real security filter chain and real JWT signing — not mocked security.

---

## Environment Variables

| Variable | Default | Used by |
|----------|---------|---------|
| `JWT_SECRET` | `ThisIsAVeryLong…12345` (local dev only) | Both services |
| `MONGO_URI` | `mongodb://localhost:27017/auth-db` or `catalog-db` | Per service |

> **Security note:** `JWT_SECRET` has a hardcoded fallback for local development convenience. Any deployment without an explicit `JWT_SECRET` will use a publicly known value and tokens can be forged. Always set `JWT_SECRET` in any non-local environment.

```bash
# Example: run both services locally with explicit vars
JWT_SECRET=my-local-secret MONGO_URI=mongodb://localhost:27017/auth-db    mvn -pl auth-service spring-boot:run
JWT_SECRET=my-local-secret MONGO_URI=mongodb://localhost:27017/catalog-db mvn -pl catalog-service spring-boot:run
```

**The same `JWT_SECRET` must be set in both services** — the auth service signs tokens with it and the catalog service verifies them.

---

## Browser (Playwright) Tests

End-to-end tests live in `e2e/search.spec.js` and cover the full browser journey: login, multi-word search (spaces as `%20`), literal `+` search, pagination, the page-1000 cap, and stale-state behaviour after a failed request.

```bash
# Install once
npm install -D @playwright/test
npx playwright install chromium

# Start the full stack first (three terminals)
mvn -pl auth-service    spring-boot:run
mvn -pl catalog-service spring-boot:run
cd ui && npm run dev

# Run the browser tests
npx playwright test --config=e2e/playwright.config.js
```

---

## Performance Benchmark

`scripts/benchmark.sh` measures search latency against the running stack across four query shapes: broad prefix, category-filtered prefix, deep page (page 500), and empty query. It logs in automatically, discards 5 warmup requests, and prints min/p50/p95/max for each suite.

```bash
# Start the full stack first, then:
./scripts/benchmark.sh

# Or point at a non-default host:
./scripts/benchmark.sh http://my-host:8082
```

---

## AI Tools Used

**Kiro IDE** (Claude-based agentic assistant) was used throughout this exercise as a pair-programming tool. Specific uses:

- Generating the Maven multi-module migration from Gradle, then verifying the build compiled and all tests passed
- Proposing the `oauth2-resource-server` approach for JWT — challenged against the original JJWT approach; chose oauth2 because it eliminates a custom filter and the JJWT dependency
- Identifying the `+`-as-space Spring `@RequestParam` decoding issue (spec A4); the fix of reading from the raw query string was verified by running the specific test case
- Drafting `GlobalExceptionHandler`; the shape was verified by running curl against each error path
- Writing test cases for acceptance criteria A1–A7; each was run against the live stack and confirmed
- Identifying the browser space-encoding bug (`URLSearchParams` sending `+` for spaces) and fixing `api.js` to use `%20`
- Writing the `scripts/benchmark.sh` script and `e2e/search.spec.js` Playwright tests

All generated code was read, understood, and verified before commit. No code was blindly accepted.

### Known gaps

- **Playwright tests** — `e2e/search.spec.js` is written and covers all A3–A9 browser journeys, but the test run output has not been committed. Run with `npx playwright test --config=e2e/playwright.config.js` against the live stack.
- **Benchmark output** — `scripts/benchmark.sh` is reproducible but no run output is committed. The p95 figure in the performance section above was measured manually; re-run with the script to verify.
- **MongoDB explain output** — index use for the quoted-regex prefix search is reasoned from the index structure but no `explain('executionStats')` JSON has been captured and committed.

---

## Detailed Documentation

- [Auth Service](docs/auth-service.md) — API, JWT format, security chain, seeding
- [Catalog Service](docs/catalog-service.md) — search implementation, indexes, data model
- [UI](docs/ui.md) — pages, request lifecycle, token handling
- [OpenAPI Spec](docs/openapi.yaml)
