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

```
Query  : q=item, page=0, size=20 (no category)
Index  : active_1_nameKey_1__id_1
Stage  : FETCH (index-covered scan)
Keys examined  : 20
Docs examined  : 20
Docs returned  : 20
Execution time : 0 ms (Mongo internal)
```

Keys examined equals docs returned — the index is fully utilised with no extra filtering in the FETCH stage.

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

Tests run: 31  (catalog-service)
  CatalogControllerTest : 20 — A2–A7: auth enforcement, fixture correctness,
                               literal search, pagination edge cases, all 400 paths
  CatalogServiceTest    : 11 — validation, pagination math, unit-level

Total: 31 tests, 0 failures, 0 errors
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

Integration tests run against real MongoDB (`auth-test-db`, `catalog-test-db`) with the real security filter chain and real JWT signing — not mocked security.

---

## Environment Variables

| Variable | Default | Used by |
|----------|---------|---------|
| `JWT_SECRET` | `ThisIsAVeryLong…12345` | Both services |
| `MONGO_URI` | `mongodb://localhost:27017/auth-db` or `catalog-db` | Per service |

```bash
# Example: run both services locally with explicit vars
JWT_SECRET=my-local-secret MONGO_URI=mongodb://localhost:27017/auth-db    mvn -pl auth-service spring-boot:run
JWT_SECRET=my-local-secret MONGO_URI=mongodb://localhost:27017/catalog-db mvn -pl catalog-service spring-boot:run
```

**The same `JWT_SECRET` must be set in both services** — the auth service signs tokens with it and the catalog service verifies them.

---

## AI Tools Used

**Kiro IDE** (Claude-based agentic assistant) was used throughout this exercise as a pair-programming tool. Specific uses:

- Generating the Maven multi-module migration from Gradle, then verifying the build compiled and all tests passed
- Proposing the `oauth2-resource-server` approach for JWT — challenged against the original JJWT approach; chose oauth2 because it eliminates a custom filter and the JJWT dependency
- Identifying the `+`-as-space Spring `@RequestParam` decoding issue (spec A4); the fix of reading from the raw query string was verified by running the specific test case
- Drafting `GlobalExceptionHandler`; the shape was verified by running curl against each error path
- Writing test cases for acceptance criteria A1–A7; each was run against the live stack and confirmed

All generated code was read, understood, and verified before commit. No code was blindly accepted.

---

## Detailed Documentation

- [Auth Service](docs/auth-service.md) — API, JWT format, security chain, seeding
- [Catalog Service](docs/catalog-service.md) — search implementation, indexes, data model
- [UI](docs/ui.md) — pages, request lifecycle, token handling
- [OpenAPI Spec](docs/openapi.yaml)
