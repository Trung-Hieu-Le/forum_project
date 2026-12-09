#!/usr/bin/env bash
# Runs the Playwright suite against the docker compose stack. Needs only Docker on the host.
#   ./e2e/run.sh            start (or reuse) the stack, run the tests
#   KEEP_STACK=0 ./e2e/run.sh   also stop the stack afterwards
set -euo pipefail
cd "$(dirname "$0")/../.."

PLAYWRIGHT_VERSION="$(node -p "require('./frontend/package.json').devDependencies['@playwright/test'].replace(/^[^0-9]*/, '')" 2>/dev/null || true)"
if [ -z "$PLAYWRIGHT_VERSION" ]; then
  PLAYWRIGHT_VERSION="$(grep -m1 '"@playwright/test"' frontend/package.json | sed -E 's/.*"[^0-9]*([0-9][^"]*)".*/\1/')"
fi

# The suite signs in many times from one IP, so the stack runs with the auth rate limits scaled up.
# (Restart the stack without this variable to get the production limits back.)
( cd docker && APP_AUTH_RATE_LIMIT_MULTIPLIER=50 docker compose up -d --build )

echo "Waiting for the backend to become healthy..."
until [ "$(docker inspect -f '{{.State.Health.Status}}' forum-backend 2>/dev/null)" = "healthy" ]; do sleep 3; done

# shellcheck disable=SC1091
set -a; . docker/.env; set +a
BASE="${E2E_BASE_URL:-http://localhost:8888}"
RUN_ID="$(date +%s)"
export E2E_PASSWORD="E2e-Passw0rd-${RUN_ID}"

# Two throw-away accounts. Registration needs e-mail verification, which in this stack only logs the
# link, so the script marks the accounts verified directly in MySQL (test setup, not application code).
for who in alice bob; do
  user="e2e${who}${RUN_ID}"
  curl -fsS -X POST "$BASE/api/auth/register" -H 'Content-Type: application/json' \
    -d "{\"username\":\"$user\",\"email\":\"$user@example.test\",\"fullname\":\"E2E ${who}\",\"phone\":\"\",\"password\":\"$E2E_PASSWORD\",\"confirmPassword\":\"$E2E_PASSWORD\"}" >/dev/null
  docker exec forum-mysql mysql -uroot -p"${MYSQL_ROOT_PASSWORD}" "${MYSQL_DATABASE}" \
    -e "UPDATE users SET email_verified = 1 WHERE username = '$user'" 2>/dev/null
  export "E2E_USER_${who^^}=$user"
done

cleanup() {
  # Remove everything the run created (children first because of the foreign keys), then re-sync the
  # per-topic counters the application maintains incrementally.
  docker exec -i forum-mysql mysql -uroot -p"${MYSQL_ROOT_PASSWORD}" "${MYSQL_DATABASE}" 2>/dev/null <<SQL || true
SET @ids = (SELECT GROUP_CONCAT(id) FROM users WHERE username LIKE 'e2e%${RUN_ID}');
SET @topics = (SELECT GROUP_CONCAT(DISTINCT topic_id) FROM threads WHERE FIND_IN_SET(user_id, @ids));
DELETE FROM inbox_notifications WHERE FIND_IN_SET(recipient_id, @ids) OR FIND_IN_SET(actor_id, @ids);
DELETE FROM comments WHERE parent_comment_id IS NOT NULL AND (FIND_IN_SET(user_id, @ids)
  OR thread_id IN (SELECT id FROM threads WHERE FIND_IN_SET(user_id, @ids)));
DELETE FROM comments WHERE FIND_IN_SET(user_id, @ids)
  OR thread_id IN (SELECT id FROM threads WHERE FIND_IN_SET(user_id, @ids));
DELETE FROM threads WHERE FIND_IN_SET(user_id, @ids);
DELETE FROM refresh_tokens WHERE FIND_IN_SET(user_id, @ids);
DELETE FROM users WHERE FIND_IN_SET(id, @ids);
UPDATE topics t SET
  thread_count = (SELECT COUNT(*) FROM threads x WHERE x.topic_id = t.id AND x.status <> 'DELETED'),
  comment_count = (SELECT COUNT(*) FROM comments c JOIN threads x ON x.id = c.thread_id
                   WHERE x.topic_id = t.id AND c.deleted = 0)
  WHERE FIND_IN_SET(t.id, @topics);
SQL
}
trap cleanup EXIT

docker run --rm --network host --ipc=host \
  -v "$PWD/frontend":/work -w /work \
  -e E2E_BASE_URL="$BASE" -e E2E_PASSWORD -e E2E_USER_ALICE -e E2E_USER_BOB \
  "mcr.microsoft.com/playwright:v${PLAYWRIGHT_VERSION}-noble" \
  npx playwright test "$@"
