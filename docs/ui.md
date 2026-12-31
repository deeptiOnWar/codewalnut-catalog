# UI

React 19 + Bootstrap 5 single-page application for the SearchHub catalog.

**Port:** 5173 (Vite dev server)  
**Package manager:** npm  
**Proxy:** Vite forwards `/api/auth/*` → 8081 and `/api/products/*` → 8082

---

## Pages

### LoginPage (`src/pages/LoginPage.jsx`)

- Username and password fields with `<label>` elements (accessible)
- Shows a spinner while the request is in flight
- Shows the error message from the API on failure (generic message, not the raw error)
- On success, stores the token + role in memory and navigates to SearchPage
- Disables inputs during submission to prevent double-submit

### SearchPage (`src/pages/SearchPage.jsx`)

- Name prefix input (labeled) with **300 ms debounce** — no request is fired per keystroke
- Category dropdown (`All categories`, `Tools`, `Office`, `Electronics`)
- Changing either input resets `page` to 0 before searching
- Abort controller cancels any in-flight request before sending a new one — stale responses never overwrite a newer result
- Shows a spinner while loading, error message on failure, "No products found" when total is 0
- Shows total count above the table (`1,234 products found`)
- Admin users see a **Hide** button per row; viewer users do not
- After hiding, the page re-fetches automatically
- 401 response clears the session and redirects to login

---

## Components

### ProductTable (`src/components/ProductTable.jsx`)

Renders a Bootstrap-styled responsive table. Columns: ID, Name, Category, Price (formatted as USD e.g. `$100.00`), and optionally a Hide action column for admins.

### Pagination (`src/components/Pagination.jsx`)

Previous / Next buttons with the current page indicator. Previous is disabled on page 0; Next is disabled on the last page.

---

## API layer (`src/api.js`)

All HTTP calls go through this module. No component talks to the network directly.

| Function | Method | Endpoint | Description |
|----------|--------|----------|-------------|
| `login(username, password)` | POST | `/api/auth/login` | Returns `{ accessToken, role }` |
| `searchProducts({ q, category, page, size, signal })` | GET | `/api/products/search` | Returns `{ items, page, size, total, totalPages }` |
| `setVisibility(id, active)` | PATCH | `/api/products/{id}/visibility` | Hides or unhides a product |

An Axios request interceptor attaches `Authorization: Bearer <token>` to every call that goes through the shared `http` instance. The `login` call uses a plain `axios` instance (no token needed).

---

## Auth store (`src/auth.js`)

```js
auth.setSession(token, role)   // called after successful login
auth.clearSession()            // called on logout or 401
auth.getToken()                // used by the Axios interceptor
auth.getRole()                 // used to decide whether to show Hide button
auth.isLoggedIn()              // used by App.jsx to decide which page to show
```

The token is stored in **two module-level variables** (`_token`, `_role`). It is never written to `localStorage` or `sessionStorage`. Refreshing the page loses the session and requires sign-in again.

---

## Vite proxy (`vite.config.js`)

```js
server: {
  proxy: {
    '/api/auth':     'http://localhost:8081',
    '/api/products': 'http://localhost:8082',
  }
}
```

The browser only ever speaks to `localhost:5173`. CORS is not an issue in development.

---

## Request lifecycle (search)

```
User types "alph"
    └── debounce timer starts (300 ms)

User types "alpha" (within 300 ms)
    └── previous timer cleared, new timer starts

300 ms pass
    ├── previous AbortController.abort() — in-flight request (if any) is cancelled
    ├── new AbortController created
    ├── page reset to 0
    └── GET /api/products/search?q=alpha&page=0&size=20 sent

Response arrives
    └── if not aborted → setResult(data), setLoading(false)
    └── if aborted (CanceledError / AbortError) → ignored silently
```

---

## Run

```bash
cd ui
npm install
npm run dev      # development server on :5173
npm run build    # production build to ui/dist/
npm run lint     # oxlint
```

---

## Dependencies

| Package | Purpose |
|---------|---------|
| `react` + `react-dom` | UI framework |
| `axios` | HTTP client (request interceptor for bearer token) |
| `bootstrap` | CSS utility classes and components |
| `vite` | Dev server + build tool |
| `@vitejs/plugin-react` | JSX transform |
| `oxlint` | Fast JS/JSX linter |
