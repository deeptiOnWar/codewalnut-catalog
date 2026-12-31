#!/usr/bin/env bash
# benchmark.sh — measure catalog search latency against a running stack
#
# Usage:
#   ./scripts/benchmark.sh [BASE_URL] [TOKEN]
#
# Defaults:
#   BASE_URL  http://localhost:8082
#   TOKEN     obtained by logging in as viewer (requires auth service on :8081)
#
# Prerequisites: curl, bc, jq (optional — used for pretty-printing explain output)
#
# The script runs TOTAL requests against three query shapes and discards the
# first WARMUP requests from each set before computing min/p50/p95/max.

set -euo pipefail

BASE_URL="${1:-http://localhost:8082}"
AUTH_URL="http://localhost:8081"
WARMUP=5
TOTAL=65   # matches the README methodology

# ── Obtain a viewer token ──────────────────────────────────────────────────
echo "Logging in as viewer..."
TOKEN=$(curl -sf -X POST "$AUTH_URL/api/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"username":"viewer","password":"ViewerDemo123!"}' \
  | grep -o '"accessToken":"[^"]*"' | cut -d'"' -f4)

if [[ -z "$TOKEN" ]]; then
  echo "ERROR: could not obtain token. Is the auth service running on $AUTH_URL?" >&2
  exit 1
fi
echo "Token obtained."

# ── Helpers ────────────────────────────────────────────────────────────────
measure() {
  local url="$1"
  curl -so /dev/null -w "%{time_total}" \
    -H "Authorization: Bearer $TOKEN" \
    "$url"
}

stats() {
  # Read space-separated ms values from stdin, print min/p50/p95/max
  local -a vals=("$@")
  local n=${#vals[@]}
  local sorted
  sorted=$(printf '%s\n' "${vals[@]}" | sort -n)
  local min  p50  p95  max
  min=$(echo "$sorted" | head -1)
  max=$(echo "$sorted" | tail -1)
  p50=$(echo "$sorted" | sed -n "$((n / 2 + 1))p")
  p95=$(echo "$sorted" | sed -n "$((n * 95 / 100 + 1))p")
  printf "  min=%s ms  p50=%s ms  p95=%s ms  max=%s ms\n" \
    "$(ms "$min")" "$(ms "$p50")" "$(ms "$p95")" "$(ms "$max")"
}

ms() {
  # Convert curl's fractional seconds (e.g. 0.084) to milliseconds
  printf "%.0f" "$(echo "$1 * 1000" | bc)"
}

run_suite() {
  local label="$1"
  local url="$2"
  echo ""
  echo "── $label"
  echo "   URL: $url"
  local -a times=()
  for i in $(seq 1 $TOTAL); do
    t=$(measure "$url")
    if [[ $i -gt $WARMUP ]]; then
      times+=("$t")
    fi
  done
  stats "${times[@]}"
}

# ── Suites ─────────────────────────────────────────────────────────────────
echo ""
echo "Benchmark: $((TOTAL - WARMUP)) measured requests per suite ($WARMUP warmup discarded)"
echo "Dataset  : 50,007 products"
echo "Target   : p95 < 200 ms"

run_suite \
  "Broad prefix — q=item, page=0, size=20 (matches ~50,000 docs)" \
  "$BASE_URL/api/products/search?q=item&page=0&size=20"

run_suite \
  "Category filter — q=alpha, category=TOOLS, page=0, size=20" \
  "$BASE_URL/api/products/search?q=alpha&category=TOOLS&page=0&size=20"

run_suite \
  "Deep page — q=item, page=500, size=20" \
  "$BASE_URL/api/products/search?q=item&page=500&size=20"

run_suite \
  "Empty q (all active products), page=0, size=20" \
  "$BASE_URL/api/products/search?page=0&size=20"

echo ""
echo "Done."
