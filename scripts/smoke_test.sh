#!/usr/bin/env bash
set -euo pipefail

BASE="${1:-http://127.0.0.1:8787}"
KEY="${GEMINI_API_KEY:-}"

echo "== health =="
curl -fsS "$BASE/health"
echo

echo "== assist without key (expect 401) =="
code=$(curl -sS -o /tmp/omnassist_body.json -w '%{http_code}' \
  -H 'Content-Type: application/json' \
  -d '{"action":"translate","text":"سلام","source_lang":"Persian","target_lang":"English","tone":"casual"}' \
  "$BASE/v1/assist" || true)
echo "HTTP $code"
cat /tmp/omnassist_body.json
echo

if [[ -n "$KEY" ]]; then
  echo "== assist with GEMINI_API_KEY =="
  curl -fsS \
    -H 'Content-Type: application/json' \
    -H "X-Gemini-API-Key: $KEY" \
    -d '{"action":"translate","text":"سلام خوبی؟","source_lang":"Persian","target_lang":"English","tone":"casual"}' \
    "$BASE/v1/assist"
  echo
else
  echo "(skip live Gemini call — export GEMINI_API_KEY to test end-to-end)"
fi
