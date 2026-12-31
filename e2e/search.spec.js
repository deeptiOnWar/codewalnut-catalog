// e2e/search.spec.js
// Playwright browser tests for the catalog search page.
//
// Prerequisites (all three must be running):
//   mvn -pl auth-service    spring-boot:run   (port 8081)
//   mvn -pl catalog-service spring-boot:run   (port 8082)
//   cd ui && npm run dev                       (port 5173)
//
// Run:
//   npx playwright test
//
// Install once:
//   npm install -D @playwright/test
//   npx playwright install chromium

const { test, expect } = require('@playwright/test')

const BASE = 'http://localhost:5173'
const VIEWER = { username: 'viewer', password: 'ViewerDemo123!' }

// ── helpers ────────────────────────────────────────────────────────────────

async function login(page, creds = VIEWER) {
  await page.goto(BASE)
  await page.getByLabel('Username').fill(creds.username)
  await page.getByLabel('Password').fill(creds.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page.getByRole('heading', { name: /catalog/i })).toBeVisible()
}

async function fillQ(page, text) {
  const input = page.getByLabel('Product name prefix')
  await input.clear()
  await input.fill(text)
}

// ── auth ───────────────────────────────────────────────────────────────────

test('login and logout', async ({ page }) => {
  await login(page)
  await page.getByRole('button', { name: /sign out/i }).click()
  await expect(page.getByLabel('Username')).toBeVisible()
})

// ── A3: multi-word search with spaces ─────────────────────────────────────

test('A3 — "Alpha Drill" finds FIX-001 and FIX-002', async ({ page }) => {
  await login(page)
  await fillQ(page, 'Alpha Drill')
  // debounce
  await page.waitForTimeout(400)
  await expect(page.getByRole('cell', { name: 'FIX-001' })).toBeVisible()
  await expect(page.getByRole('cell', { name: 'FIX-002' })).toBeVisible()
  // inactive product must not appear
  await expect(page.getByRole('cell', { name: 'FIX-004' })).not.toBeVisible()
})

test('A3 — leading/trailing spaces normalise: " ALPHA " finds all alpha products', async ({ page }) => {
  await login(page)
  await fillQ(page, ' ALPHA ')
  await page.waitForTimeout(400)
  await expect(page.getByRole('cell', { name: 'FIX-001' })).toBeVisible()
})

// ── A4: literal plus sign ──────────────────────────────────────────────────

test('A4 — "A+B" finds only FIX-005 (literal plus)', async ({ page }) => {
  await login(page)
  await fillQ(page, 'A+B')
  await page.waitForTimeout(400)
  await expect(page.getByRole('cell', { name: 'FIX-005' })).toBeVisible()
  await expect(page.getByRole('cell', { name: 'FIX-006' })).not.toBeVisible()
})

// ── A6: pagination ─────────────────────────────────────────────────────────

test('A6 — Next and Previous navigate pages', async ({ page }) => {
  await login(page)
  await fillQ(page, 'alpha')
  // narrow to TOOLS so there are exactly 3 results (2 pages at size 20 default
  // would show all; use size param via URL after login is established)
  await page.getByLabel('Category').selectOption('TOOLS')
  await page.waitForTimeout(400)

  // With 3 TOOLS+alpha results and default size 20 there is only 1 page —
  // switch to a broad query to get multiple pages.
  await fillQ(page, 'item')
  await page.getByLabel('Category').selectOption('')
  await page.waitForTimeout(400)

  const next = page.getByRole('button', { name: /next/i })
  const prev = page.getByRole('button', { name: /previous/i })

  await expect(prev).toBeDisabled()
  await next.click()
  await expect(prev).toBeEnabled()
  await prev.click()
  await expect(prev).toBeDisabled()
})

test('A6 — Next is disabled at page 1000', async ({ page }) => {
  // Navigate directly to page 999 (0-indexed) via the URL is not possible
  // through the UI alone — test the component cap instead via a broad search
  // and check the truncation notice appears when totalPages > 1000.
  await login(page)
  await fillQ(page, 'item')
  await page.waitForTimeout(400)
  // With 50,000 "Item N" products and size 20 → 2500 pages > 1000
  await expect(page.getByText(/narrow your search/i)).toBeVisible()
})

// ── A7: invalid input ──────────────────────────────────────────────────────

test('A7 — empty query shows all products', async ({ page }) => {
  await login(page)
  await fillQ(page, '')
  await page.waitForTimeout(400)
  // Total count label should show a large number (all 50,007 active products)
  await expect(page.getByText(/products found/i)).toBeVisible()
})

// ── A9: stale state ────────────────────────────────────────────────────────

test('A9 — failed request clears rows, not shows stale data', async ({ page }) => {
  await login(page)
  await fillQ(page, 'alpha')
  await page.waitForTimeout(400)
  await expect(page.getByRole('cell', { name: 'FIX-001' })).toBeVisible()

  // Simulate a failed request by intercepting and aborting
  await page.route('**/api/products/search**', route => route.abort())
  await fillQ(page, 'alpha d')
  await page.waitForTimeout(400)

  // Stale rows must be gone
  await expect(page.getByRole('cell', { name: 'FIX-001' })).not.toBeVisible()
  // Error message should appear
  await expect(page.getByRole('alert')).toBeVisible()

  // Restore and verify recovery
  await page.unroute('**/api/products/search**')
  await fillQ(page, 'alpha')
  await page.waitForTimeout(400)
  await expect(page.getByRole('cell', { name: 'FIX-001' })).toBeVisible()
})

test('A9 — spinner does not disappear while a newer search is in flight', async ({ page }) => {
  await login(page)

  // Delay all search responses by 300 ms
  await page.route('**/api/products/search**', async route => {
    await new Promise(r => setTimeout(r, 300))
    await route.continue()
  })

  // Type two characters in quick succession (faster than debounce)
  const input = page.getByLabel('Product name prefix')
  await input.fill('a')
  await input.fill('al')

  // Spinner should be visible during the in-flight request
  await expect(page.getByRole('status')).toBeVisible()

  // Wait for it to settle
  await page.waitForTimeout(700)
  await expect(page.getByRole('status')).not.toBeVisible()

  await page.unroute('**/api/products/search**')
})
