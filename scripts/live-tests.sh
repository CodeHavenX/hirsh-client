#!/usr/bin/env bash
# Runs the live tests (docs/user-journeys.md) against a clean backend and database of their own,
# started for the run and removed after it. Anything already running, such as your own backend on
# port 8080 and its database, is left alone.
#
#   scripts/live-tests.sh                                  every live test
#   scripts/live-tests.sh --tests '*DesktopRolesTest'      only some; takes any Gradle option
#
# Needs Docker, and the backend's repository next to this one or at $HIRSH_DIR. Without xvfb-run
# installed, the desktop app's windows open on your screen: leave the mouse and clipboard alone.
set -euo pipefail

client=$(cd "$(dirname "$0")/.." && pwd)
backend=$(cd "${HIRSH_DIR:-$client/../hirsh}" && pwd)
work=$(mktemp -d)
backend_pid=
database=

stop() {
    if [ -n "$backend_pid" ]; then kill "$backend_pid" 2>/dev/null || true; wait "$backend_pid" 2>/dev/null || true; fi
    if [ -n "$database" ]; then docker rm -f "$database" >/dev/null; fi
    rm -rf "$work" "$client/composeApp/build/tmp/liveTests"
}
trap stop EXIT
trap 'exit 130' INT TERM

free_port() { python3 -c 'import socket; s = socket.socket(); s.bind(("127.0.0.1", 0)); print(s.getsockname()[1])'; }

wait_for() { # what, seconds, command...
    local what=$1 seconds=$2
    shift 2
    for _ in $(seq "$seconds"); do
        if "$@" >/dev/null 2>&1; then return; fi
        sleep 1
    done
    echo "$what did not start within ${seconds}s" >&2
    if [ -f "$work/backend.log" ]; then tail -n 40 "$work/backend.log" >&2; fi
    exit 1
}

echo "Building the backend at $backend ($(git -C "$backend" rev-parse --abbrev-ref HEAD))"
(cd "$backend" && ./gradlew --quiet bootJar)
cp "$(ls "$backend"/build/libs/*.jar | grep -v -- -plain | head -n 1)" "$work/backend.jar"

echo "Starting a clean database and backend"
database=$(docker run -d --rm -p 127.0.0.1::5432 --tmpfs /var/lib/postgresql/data -e POSTGRES_PASSWORD=live-tests \
    -v "$backend/docker/postgres-init:/docker-entrypoint-initdb.d:ro" postgres:15)
# Over TCP: the image's first start, which only sets things up, doesn't listen there.
wait_for "The database" 60 docker exec "$database" psql -h 127.0.0.1 -U postgres -c "select 1"

export E2E_SERVER_URL="http://localhost:$(free_port)"
export E2E_WEB_PORT=$(free_port)
export E2E_CONNECTION_PORT=$(free_port)
export HIRSH_ADMIN_USERNAME=admin HIRSH_ADMIN_PASSWORD=live-tests-only
DB_PORT=$(docker port "$database" 5432/tcp | head -n 1 | sed 's/.*://') DB_PASSWORD=live-tests \
    SERVER_PORT=${E2E_SERVER_URL##*:} CORS_ALLOWED_ORIGIN="http://localhost:$E2E_WEB_PORT" STORAGE_BASE_PATH="$work/storage" \
    java -Xmx512m -Djava.io.tmpdir="$work" -jar "$work/backend.jar" >"$work/backend.log" 2>&1 &
backend_pid=$!
wait_for "The backend" 120 curl -s -o /dev/null "$E2E_SERVER_URL/actuator/health"

display=()
if command -v xvfb-run >/dev/null; then display=(xvfb-run --auto-servernum --server-args="-screen 0 1920x1080x24"); fi
cd "$client"
"${display[@]}" ./gradlew :composeApp:desktopIntegrationTest --rerun --console=plain "$@"
