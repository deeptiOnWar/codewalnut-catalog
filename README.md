# SearchHub Catalog

Full-stack product search application built as a CodeWalnut engineering exercise.

**Stack:** React 19 + Bootstrap 5 · Spring Boot 3.5 · MongoDB · Maven multi-module · Java 17

---

## Architecture

```
Browser (localhost:5173)
    │
    ├── POST /api/auth/*   ──proxy──▶  Auth Service    (localhost:8081)
    │                                       │
    │                                       └── MongoDB: auth-db (users)
    │
    └── GET/PATCH /api/products/*  ──proxy──▶  Catalog Service  (localhost:8082)
                                                    │
                                                    └── MongoDB: catalog-db (products)
```

The Vite dev server proxies all `/api/*` requests so the browser never directly contacts the backend ports.

---

## Prerequisites

| Tool | Version |
|------|---------|
| Java | 17+ |
| Maven | 3.6+ |
| Node.js | 18+ |
| MongoDB | 7.0 (local install or Docker) |

---

## Quick Start

### 1. Start MongoDB


 use a local MongoDB install (must be running on `localhost:27017`).

### 2. Start auth service (port 8081)
```bash
mvn -pl auth-service spring-boot:run
```
Seeds `viewer` and `admin` accounts on first run.

### 3. Start catalog service (port 8082)
```bash
mvn -pl catalog-service spring-boot:run
```
Creates indexes and seeds 50,007 products on first run (~10 s).

### 4. Start UI (port 5173)
```bash
cd ui
npm install
npm run dev
```

Open **http://localhost:5173**

---

## Credentials

| Role | Username | Password |
|------|----------|----------|
| Viewer | `viewer` | `ViewerDemo123!` |
| Admin | `admin` | `AdminDemo123!` |

---

## Run Tests

```bash
mvn test
```

Both services need MongoDB running. Unit tests run without MongoDB; integration tests use `auth-test-db` and `catalog-test-db`.

---

## API Summary

| Method | Path | Auth required | Description |
|--------|------|---------------|-------------|
| `POST` | `/api/auth/login` | None | Returns JWT + role |
| `GET` | `/api/products/search` | VIEWER or ADMIN | Paginated prefix search |
| `PATCH` | `/api/products/{id}/visibility` | ADMIN only | Hide / unhide a product |

---

## Environment Variables

| Variable | Default | Used by |
|----------|---------|---------|
| `JWT_SECRET` | `ThisIsAVeryLong…12345` | Both services |
| `MONGO_URI` (auth) | `mongodb://localhost:27017/auth-db` | Auth service |
| `MONGO_URI` (catalog) | `mongodb://localhost:27017/catalog-db` | Catalog service |

Both services read `${MONGO_URI}` with their own default. Set per-process when running both locally:

```bash
MONGO_URI=mongodb://localhost:27017/auth-db    mvn -pl auth-service    spring-boot:run
MONGO_URI=mongodb://localhost:27017/catalog-db mvn -pl catalog-service spring-boot:run
```

---

## Project Structure

```
codewalnut-catalog/
├── pom.xml                        Parent Maven POM
├── auth-service/                  Spring Boot — login, JWT signing
│   ├── pom.xml
│   └── src/
│       └── main/java/com/codewalnut/auth/
│           ├── AuthApplication.java
│           ├── AuthConfig.java        Security, JwtEncoder, user seeder
│           ├── LoginController.java   POST /api/auth/login
│           ├── TokenService.java      JWT issuance (NimbusJwtEncoder, HS256)
│           ├── UserAccount.java       MongoDB document record
│           └── UserRepository.java
├── catalog-service/               Spring Boot — search, visibility, JWT verification
│   ├── pom.xml
│   └── src/
│       └── main/java/com/codewalnut/catalog/
│           ├── CatalogApplication.java
│           ├── CatalogConfig.java     Indexes + product seeder
│           ├── CatalogController.java GET /api/products/search, PATCH /visibility
│           ├── CatalogService.java    Search logic, validation, MongoDB queries
│           ├── Product.java           MongoDB document record
│           ├── SearchResponse.java    Response DTO (record + nested ProductView)
│           └── SecurityConfig.java   oauth2ResourceServer, role-based access
├── ui/                            React + Bootstrap + Vite
│   └── src/
│       ├── api.js                 All HTTP calls (login, search, visibility)
│       ├── auth.js                In-memory token store
│       ├── pages/
│       │   ├── LoginPage.jsx
│       │   └── SearchPage.jsx
│       └── components/
│           ├── ProductTable.jsx
│           └── Pagination.jsx
├── docs/
│   ├── openapi.yaml               OpenAPI 3.0 spec (importable in Postman)
│   ├── auth-service.md            Auth service deep-dive
│   ├── catalog-service.md         Catalog service deep-dive
│   └── ui.md                      UI deep-dive
└── docker-compose.yml             MongoDB
```

---

## Detailed Documentation

- [Auth Service](docs/auth-service.md)
- [Catalog Service](docs/catalog-service.md)
- [UI](docs/ui.md)
- [OpenAPI Spec](docs/openapi.yaml) — import into Postman via `https://raw.githubusercontent.com/deeptiOnWar/codewalnut-catalog/feature/search-api/docs/openapi.yaml`

---

## Design Decisions

### Maven over Gradle
Matches the CodeWalnut greenfield scaffold exactly (Spring Boot 3.5, multi-module parent POM).

### oauth2-resource-server instead of manual JJWT filter
Spring Security's built-in `NimbusJwtDecoder` handles signature verification, issuer validation, and expiry in one line. Eliminates a custom `OncePerRequestFilter` and the JJWT dependency entirely.

### Records instead of Lombok classes
Java records (`Product`, `UserAccount`, `SearchResponse`) are immutable by default, require no annotations, and match the greenfield scaffold style.

### Flat package structure
One package per service (`com.codewalnut.auth`, `com.codewalnut.catalog`) keeps navigation simple for a small bounded context. Sub-packages add indirection without benefit at this scale.

### In-memory token storage (UI)
The token is held in a JS module variable. It never touches `localStorage` or `sessionStorage`, so it cannot be read by other tabs or persisted across page refreshes. This matches the spec requirement that the browser is not trusted for authorization.

### Literal prefix search with Pattern.quote
`Pattern.quote(normalizedQ)` escapes all regex metacharacters before the string is used in a MongoDB regex query. This means `q=.*` returns zero results (not the whole catalog) and `q=A+B` matches the literal string `a+b`.

### q parameter read from raw query string
Spring's `@RequestParam` decodes `+` as a space (HTML form encoding convention). Reading `q` from `HttpServletRequest.getQueryString()` and manually percent-decoding (without converting `+` to space) preserves `A+B` as a literal plus sign, satisfying spec criterion A4.

---

## AI Tools Used

Kiro IDE (Claude-based) was used as a coding assistant throughout. All generated code was reviewed, tested, and verified against the spec acceptance criteria before commit. The agent was challenged on the JWT migration approach (oauth2-resource-server vs JJWT) and the `+` encoding fix.
