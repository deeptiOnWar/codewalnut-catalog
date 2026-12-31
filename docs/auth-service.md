# Auth Service

Spring Boot service responsible for authenticating users and issuing signed JWTs.

**Port:** 8081  
**Database:** `auth-db` (MongoDB)  
**Package:** `com.codewalnut.auth`

---

## Responsibilities

- Validate username/password against BCrypt hashes stored in MongoDB
- Issue a signed HS256 JWT on successful login
- Seed the two local accounts (`viewer`, `admin`) on first startup
- Expose `/actuator/health` for liveness checks

This service does **not** verify JWTs. That is the catalog service's responsibility.

---

## API

### POST /api/auth/login

Authenticates a user and returns a JWT.

**Request**
```json
{ "username": "viewer", "password": "ViewerDemo123!" }
```

**Response 200**
```json
{ "accessToken": "<signed JWT>", "role": "VIEWER" }
```

**Error responses**

| Status | Condition |
|--------|-----------|
| 400 | Blank username or password |
| 401 | Unknown user or wrong password (same message for both — no enumeration) |

**Security note:** The same `"Invalid credentials"` message is returned whether the username doesn't exist or the password is wrong. This prevents user enumeration.

---

## JWT format

| Claim | Value |
|-------|-------|
| `sub` | username |
| `iss` | `https://codewalnut-catalog` |
| `iat` | issued-at (now) |
| `exp` | now + 1800 seconds (30 minutes) |
| `roles` | `["VIEWER"]` or `["ADMIN"]` |

Algorithm: **HS256** (HMAC-SHA256). The signing key is configured via `app.jwt-secret`.

---

## Source files

| File | Purpose |
|------|---------|
| `AuthApplication.java` | Spring Boot entry point |
| `AuthConfig.java` | Security filter chain (permits `/api/auth/login` and `/actuator/health`, denies everything else), `JwtEncoder` bean, user seeder |
| `LoginController.java` | `POST /api/auth/login` handler; validates request, checks credentials, returns `LoginResponse` |
| `TokenService.java` | Builds and encodes the JWT using `NimbusJwtEncoder` |
| `UserAccount.java` | MongoDB document record (`_id` = username, `passwordHash`, `role`) |
| `UserRepository.java` | Spring Data MongoDB repository |

---

## Configuration

```yaml
# application.yml
server:
  port: 8081
spring:
  data:
    mongodb:
      uri: ${MONGO_URI:mongodb://localhost:27017/auth-db}
app:
  jwt-secret: ${JWT_SECRET:ThisIsAVeryLong...12345}
```

Override with environment variables:
```bash
export JWT_SECRET=your-secret-at-least-32-chars
export MONGO_URI=mongodb://localhost:27017/auth-db
```

---

## Security filter chain

```
All requests
    ├── /api/auth/login   → permitAll
    ├── /actuator/health  → permitAll
    └── anything else     → denyAll (not 401 — just denied at the filter level)
```

The auth service itself has **no JWT verification** — it only issues tokens. It uses stateless sessions and disables CSRF, HTTP Basic, and form login.

---

## User seeding

On startup, `AuthConfig` checks if `viewer` and `admin` exist in MongoDB. If not, it creates them with BCrypt-hashed passwords. This is idempotent — restarting the service never duplicates users.

```
viewer  →  BCrypt("ViewerDemo123!")  →  role: VIEWER
admin   →  BCrypt("AdminDemo123!")   →  role: ADMIN
```

---

## Tests

| Test class | Type | Covers |
|------------|------|--------|
| `LoginControllerTest` | Integration (real HTTP + real MongoDB) | A1: correct login, wrong password, unknown user, blank inputs, no password in response |
| `TokenServiceTest` | Unit | Correct claims, expiry, wrong-key rejection |

Run:
```bash
mvn test -pl auth-service
```

---

## Health check

```bash
curl http://localhost:8081/actuator/health
# {"status":"UP"}
```
