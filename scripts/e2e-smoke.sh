#!/usr/bin/env bash
# E2E smoke through the edge: nginx/frontend -> api-gateway -> auth/user/loan-service.
# Boots the whole stack, then checks the registration -> letter -> verification -> session chain,
# the public calculator endpoints and the internal-contour isolation.
# Requires: docker compose, curl, jq, openssl.
set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8080}"
MAILPIT_URL="${MAILPIT_URL:-http://localhost:8025}"

log() { printf '\n=== %s\n' "$*"; }

wait_for() { # url, name, attempts
  local url="$1" name="$2" attempts="${3:-90}"
  for _ in $(seq 1 "$attempts"); do
    if curl -fsS -o /dev/null "$url"; then
      return 0
    fi
    sleep 2
  done
  echo "::error::$name did not become reachable at $url" >&2
  return 1
}

expect_status() { # expected, description, curl args...
  local expected="$1" description="$2"; shift 2
  local status
  status=$(curl -sS -o /tmp/e2e-body -w '%{http_code}' "$@")
  if [[ "$status" != "$expected" ]]; then
    echo "::error::$description: expected HTTP $expected, got $status" >&2
    cat /tmp/e2e-body >&2
    return 1
  fi
  echo "ok: $description -> $status"
}

log "Boot the stack"
docker compose up -d --build

log "Wait for the gateway behind the frontend nginx"
# /api/auth/oauth/providers is public and is answered by the auth service through the gateway.
wait_for "$BASE_URL/api/auth/oauth/providers" "api-gateway" 120

log "Public endpoints through the edge"
expect_status 200 "GET /api/offers" "$BASE_URL/api/offers"
expect_status 200 "GET /api/loan-types" "$BASE_URL/api/loan-types"
expect_status 401 "GET /api/me without a token" "$BASE_URL/api/me"
expect_status 401 "GET /api/admin/users without a token" "$BASE_URL/api/admin/users"

log "Internal contour is closed at the edge"
# nginx denies /internal/ and /api/internal/ (403); the gateway would answer 404 for either path.
expect_status 403 "GET /internal/v1/users/by-phone through nginx" \
  "$BASE_URL/internal/v1/users/by-phone?phone=%2B375291234567"

log "Registration -> verification letter -> verify -> session"
EMAIL="ci-smoke-$(date +%s)-$RANDOM@smoke.local"
PASSWORD="Strong-pass-123"
REGISTER_BODY=$(printf '{"email":"%s","password":"%s"}' "$EMAIL" "$PASSWORD")
expect_status 202 "POST /api/auth/register" -X POST "$BASE_URL/api/auth/register" \
  -H 'Content-Type: application/json' -d "$REGISTER_BODY"

# A repeated registration must return the same 202 without revealing whether the email exists.
expect_status 202 "POST /api/auth/register (existing email)" -X POST "$BASE_URL/api/auth/register" \
  -H 'Content-Type: application/json' -d "$REGISTER_BODY"

TOKEN=""
for _ in $(seq 1 30); do
  MESSAGE_ID=$(curl -fsS "$MAILPIT_URL/api/v1/messages" | jq -r --arg email "$EMAIL" \
    '.messages[] | select([.To[].Address] | index($email)) | .ID' | head -n 1 || true)
  if [[ -n "${MESSAGE_ID:-}" && "$MESSAGE_ID" != "null" ]]; then
    MESSAGE_TEXT=$(curl -fsS "$MAILPIT_URL/api/v1/message/$MESSAGE_ID" | jq -r '.Text // .HTML')
    TOKEN=$(printf '%s' "$MESSAGE_TEXT" | grep -oE 'token=[A-Za-z0-9_-]+' | head -n 1 | cut -d= -f2 || true)
    [[ -n "$TOKEN" ]] && break
  fi
  sleep 2
done
if [[ -z "$TOKEN" ]]; then
  echo "::error::verification letter with a token did not arrive in Mailpit" >&2
  exit 1
fi
echo "ok: verification letter arrived and contains a token"

VERIFY_RESPONSE=$(curl -sS -D /tmp/e2e-headers -X POST "$BASE_URL/api/auth/verify-email" \
  -H 'Content-Type: application/json' -d "{\"token\":\"$TOKEN\"}")
ACCESS_TOKEN=$(printf '%s' "$VERIFY_RESPONSE" | jq -r '.accessToken // empty')
if [[ -z "$ACCESS_TOKEN" ]]; then
  echo "::error::verify-email did not return an accessToken: $VERIFY_RESPONSE" >&2
  exit 1
fi
echo "ok: verify-email returned an access token"
if ! grep -qi 'Set-Cookie: refresh_token=' /tmp/e2e-headers; then
  echo "::error::verify-email did not set the refresh cookie" >&2
  exit 1
fi
if ! grep -qi 'HttpOnly' /tmp/e2e-headers; then
  echo "::error::refresh cookie is not HttpOnly" >&2
  exit 1
fi
echo "ok: refresh cookie is HttpOnly"

log "Access token is RS256 and JWKS publishes its kid"
HEADER_ALG=$(printf '%s' "$ACCESS_TOKEN" | cut -d. -f1 | tr '_-' '/+' | base64 -d 2>/dev/null | jq -r '.alg' || true)
KID=$(printf '%s' "$ACCESS_TOKEN" | cut -d. -f1 | tr '_-' '/+' | base64 -d 2>/dev/null | jq -r '.kid' || true)
[[ "$HEADER_ALG" == "RS256" ]] || { echo "::error::access token alg is '$HEADER_ALG', expected RS256" >&2; exit 1; }
JWKS=$(curl -fsS "$BASE_URL/api/auth/.well-known/jwks.json")
printf '%s' "$JWKS" | jq -e --arg kid "$KID" '.keys[] | select(.kid == $kid) | select(.kty == "RSA")' >/dev/null \
  || { echo "::error::JWKS does not contain kid $KID" >&2; exit 1; }
if printf '%s' "$JWKS" | jq -e '.keys[] | select(.d != null)' >/dev/null; then
  echo "::error::JWKS leaks a private key parameter" >&2
  exit 1
fi
echo "ok: RS256 token with kid $KID, JWKS has the public key only"

expect_status 200 "GET /api/me with the new token" "$BASE_URL/api/me" -H "Authorization: Bearer $ACCESS_TOKEN"
if ! jq -e '.emailVerified == true' /tmp/e2e-body >/dev/null; then
  echo "::error::/api/me does not report emailVerified=true" >&2
  exit 1
fi
echo "ok: /api/me reports a verified email"

log "Login with the password"
expect_status 200 "POST /api/auth/login" -X POST "$BASE_URL/api/auth/login" \
  -H 'Content-Type: application/json' -d "$REGISTER_BODY"

log "Forged token is rejected"
expect_status 401 "GET /api/me with a forged token" "$BASE_URL/api/me" \
  -H "Authorization: Bearer $(printf '%s' "$ACCESS_TOKEN" | cut -d. -f1).Zm9yZ2Vk.c2ln"

log "E2E smoke passed"
