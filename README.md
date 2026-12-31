# codewalnut-catalog

Full-stack SearchHub catalog: 
React + Bootstrap UI,
Spring Boot auth service, 
Spring Boot catalog service, 
MongoDB.

## Prerequisites

- Java 17
- Node 18+
- Docker (for MongoDB)

## Start MongoDB

```bash
docker compose up -d
```

## Run auth service (port 8081)

```bash
./gradlew :auth-service:bootRun
```

Seeds `viewer / ViewerDemo123!` and `admin / AdminDemo123!` on first start.

## Run catalog service (port 8082)

```bash
./gradlew :catalog-service:bootRun
```

Seeds 50,007 products and creates indexes on first start (takes ~10 s).

## Run UI (port 5173)

```bash
cd ui
npm run dev
```

Vite proxies `/api/auth` → 8081 and `/api/products` → 8082.

## Run backend tests

```bash
./gradlew test
```

Both services need MongoDB running. Unit tests (service layer) run without MongoDB; integration tests (controller layer) use `catalog-test-db` / `auth-test-db`.

## Project structure

```
codewalnut-catalog/
├── auth-service/          Spring Boot — login, JWT signing
├── catalog-service/       Spring Boot — search, visibility, JWT verification
├── ui/                    React + Bootstrap + Vite
└── docker-compose.yml     MongoDB
```

## API summary

| Method | Path | Auth | Description |
|--------|------|------|-------------|
| POST | /api/auth/login | — | Returns JWT + role |
| GET  | /api/products/search | VIEWER or ADMIN | Paginated prefix search |
| PATCH | /api/products/{id}/visibility | ADMIN | Hide/unhide product |

## Environment overrides

Both services read these env vars if set:

| Variable | Default |
|----------|---------|
| `JWT_SECRET` | `ThisIsAVeryLong…12345` |
| `MONGO_AUTH_URI` | `mongodb://localhost:27017/auth-db` |
| `MONGO_CATALOG_URI` | `mongodb://localhost:27017/catalog-db` |
