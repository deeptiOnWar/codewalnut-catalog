# Catalog Service

Spring Boot service responsible for product search, pagination, and visibility management.

**Port:** 8082  
**Database:** `catalog-db` (MongoDB)  
**Package:** `com.codewalnut.catalog`

---

## Responsibilities

- Verify incoming JWTs (signature, issuer, expiry)
- Enforce role-based access (VIEWER/ADMIN)
- Execute indexed prefix search against 50,007 products
- Paginate results entirely in MongoDB (no Java-side filtering)
- Allow admins to hide/unhide products
- Seed products and create indexes on first startup

---

## API

### GET /api/products/search

Searches products by name prefix and optional category.

**Auth:** Bearer JWT with role `VIEWER` or `ADMIN`

**Query parameters**

| Parameter | Default | Validation |
|-----------|---------|------------|
| `q` | `""` | Trimmed, lowercased (Locale.ROOT); max 80 chars after trim; blank = match all active |
| `category` | `""` | Empty = all; otherwise must be exactly `TOOLS`, `OFFICE`, or `ELECTRONICS` |
| `page` | `0` | Integer 0–1000 |
| `size` | `20` | Integer 1–100 |

**Response 200**
```json
{
  "items": [
    { "id": "FIX-001", "name": "Alpha Drill", "category": "TOOLS", "priceCents": 10000 },
    { "id": "FIX-002", "name": "Alpha Drill", "category": "TOOLS", "priceCents": 12000 }
  ],
  "page": 0,
  "size": 2,
  "total": 3,
  "totalPages": 2
}
```

**Sort order:** `nameKey` ascending, then `_id` ascending (deterministic tie-breaker).

**Error responses**

| Status | Condition |
|--------|-----------|
| 400 | Invalid category, page out of range, size out of range, q > 80 chars, non-numeric page/size |
| 401 | Missing, malformed, expired, or invalid token |
| 403 | Valid token but role is insufficient |

---

### PATCH /api/products/{id}/visibility

Hides or unhides a product.

**Auth:** Bearer JWT with role `ADMIN`

**Request body**
```json
{ "active": false }
```

**Responses**

| Status | Condition |
|--------|-----------|
| 204 | Success |
| 400 | `active` field missing or not a boolean |
| 401 | Missing or invalid token |
| 403 | Role is VIEWER |
| 404 | Product ID not found |

Hidden products are excluded from all subsequent search results for both roles.

---

## Search implementation

### Query pipeline

1. `active = true` — always applied, non-negotiable
2. `nameKey` prefix regex — `^` + `Pattern.quote(normalizedQ)` (regex metacharacters are escaped, not interpreted)
3. `category` exact match — only when category parameter is non-empty
4. Sort: `nameKey ASC`, `_id ASC`
5. `skip(page * size)`, `limit(size)` — applied in MongoDB, not Java

### Why q is read from the raw query string

Spring's `@RequestParam` decodes `+` as a space (HTML form encoding). Reading `q` directly from `HttpServletRequest.getQueryString()` and percent-decoding without the `+`→space substitution means `q=A%2BB` correctly arrives as the literal string `A+B`, which then matches `a+b adapter` (spec criterion A4).

### Literal prefix, not regex

`Pattern.quote` wraps the normalized query in `\Q...\E`. This means:
- `q=.*` → matches nothing (`.` and `*` are literal)
- `q=A+B` → matches `a+b adapter` (literal plus sign)
- No regex injection from user input is possible

---

## MongoDB indexes

Two compound indexes are created on first startup by `CatalogConfig`:

```
{ active: 1, nameKey: 1, _id: 1 }          — searches without category filter
{ active: 1, category: 1, nameKey: 1, _id: 1 } — searches with category filter
```

Both indexes are created with `ensureIndex` (idempotent — safe to restart).

**Why these indexes?**

The query always filters `active = true`. Adding `category` as the second field in the second index allows MongoDB to use an equality filter before the range scan on `nameKey`. The `_id` at the end makes the sort deterministic without a separate sort stage.

A single broad index `{ active, nameKey, _id }` would satisfy all queries but would scan more keys for category-filtered searches. The two-index approach gives the query planner an optimal choice for both shapes.

---

## Data model

```java
@Document("products")
public record Product(
    @Id String id,        // e.g. "FIX-001", "ITEM-00042"
    String name,          // display name, e.g. "Alpha Drill"
    String nameKey,       // normalized: trim + lowercase, e.g. "alpha drill"
    String category,      // "TOOLS" | "OFFICE" | "ELECTRONICS"
    long priceCents,      // e.g. 10000 = $100.00
    boolean active        // false = hidden from search
)
```

`nameKey` is pre-computed at seed time. The search runs against `nameKey`, never `name`. This avoids case-insensitive collation overhead on every query.

---

## Product seed

50,007 products seeded on first startup:

| Range | IDs | Description |
|-------|-----|-------------|
| FIX-001 to FIX-007 | 7 explicit fixtures | Required by spec for deterministic test assertions |
| ITEM-00001 to ITEM-50000 | 50,000 generated | Random category, price 1–1000 USD, all active |

Seeding is skipped if the collection already has ≥ 50,007 documents.

**Explicit fixtures**

| ID | Name | Category | Active |
|----|------|----------|--------|
| FIX-001 | Alpha Drill | TOOLS | true |
| FIX-002 | Alpha Drill | TOOLS | true |
| FIX-003 | Alpha Driver | TOOLS | true |
| FIX-004 | Alpha Hidden | TOOLS | **false** |
| FIX-005 | A+B Adapter | ELECTRONICS | true |
| FIX-006 | AB Adapter | ELECTRONICS | true |
| FIX-007 | Alpha Notebook | OFFICE | true |

---

## JWT verification

`SecurityConfig` configures Spring Security's `oauth2ResourceServer` with a `NimbusJwtDecoder`:

- **Algorithm:** HS256
- **Issuer check:** `https://codewalnut-catalog` (via `JwtValidators.createDefaultWithIssuer`)
- **Expiry check:** built-in (60 s clock skew tolerance by default)
- **Role mapping:** `roles` claim → `ROLE_VIEWER` / `ROLE_ADMIN` authorities

Role-based access is declared at the `SecurityFilterChain` level:
```
GET  /api/products/search        → hasAnyRole("VIEWER", "ADMIN")
PATCH /api/products/*/visibility → hasRole("ADMIN")
/actuator/health                 → permitAll
```

---

## Source files

| File | Purpose |
|------|---------|
| `CatalogApplication.java` | Spring Boot entry point |
| `SecurityConfig.java` | JWT decoder, filter chain, role-based access rules |
| `CatalogConfig.java` | Index creation + product seeding (ApplicationRunner beans) |
| `CatalogController.java` | REST endpoints: search + visibility |
| `CatalogService.java` | Validation, MongoDB query construction, pagination math |
| `Product.java` | MongoDB document record |
| `SearchResponse.java` | Response record with nested `ProductView` |

---

## Configuration

```yaml
# application.yml
server:
  port: 8082
spring:
  data:
    mongodb:
      uri: ${MONGO_URI:mongodb://localhost:27017/catalog-db}
app:
  jwt-secret: ${JWT_SECRET:ThisIsAVeryLong...12345}
```

**The `JWT_SECRET` must be the same value used by the auth service.**

---

## Tests

| Test class | Type | Covers |
|------------|------|--------|
| `CatalogServiceTest` | Unit (Mockito) | Validation, pagination math, blank/whitespace q, invalid category, visibility 404 |
| `CatalogControllerTest` | Integration (real HTTP + real MongoDB) | A2–A7: auth enforcement, fixture correctness, literal search, pagination, all 400 edge cases |

Run:
```bash
mvn test -pl catalog-service
```

---

## Health check

```bash
curl http://localhost:8082/actuator/health
# {"status":"UP"}
```
