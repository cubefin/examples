#!/usr/bin/env bash
set -euo pipefail

component=$1
image=$2
case "$component" in
  go) port=8080 ;;
  python) port=8081 ;;
  java) port=8082 ;;
  node) port=8083 ;;
  ruby) port=8084 ;;
  dotnet) port=8085 ;;
  php) port=8086 ;;
  rust) port=8087 ;;
  *) echo "Unknown example: $component" >&2; exit 2 ;;
esac

container=$(docker run -d -e OTEL_EXPORTER_OTLP_ENDPOINT=http://127.0.0.1:1 \
  -p "127.0.0.1::$port" "$image")
body=$(mktemp)
trap 'docker rm -f "$container" >/dev/null; rm -f "$body"' EXIT
base_url="http://$(docker port "$container" "$port/tcp")"

for attempt in {1..45}; do
  if curl -fsS --max-time 2 -o /dev/null "$base_url/" 2>/dev/null; then
    break
  fi
  if [[ "$attempt" == 45 ]]; then
    docker logs "$container" >&2
    exit 1
  fi
  sleep 1
done

check() {
  local path=$1 expected=$2 status
  status=$(curl -sS --max-time 5 -o "$body" -w '%{http_code}' "$base_url$path")
  if [[ "$status" != "$expected" ]]; then
    printf '%s %s returned %s, expected %s\n' "$component" "$path" "$status" "$expected" >&2
    exit 1
  fi
  if [[ "$path" == / ]]; then
    grep -q CubeFin "$body" || { echo "$component / did not return the example page" >&2; exit 1; }
  elif [[ "$expected" != 404 ]]; then
    python3 - "$body" "$path" "$expected" <<'PY'
import json
import sys

with open(sys.argv[1]) as response:
    body = json.load(response)
assert body["route"] == sys.argv[2], body
assert body["status"] == int(sys.argv[3]), body
assert body["language"], body
assert len(body["trace_id"]) == 32 and body["trace_id"] != "0" * 32, body
PY
  fi
}

check / 200
check /hello 200
check /fail 500
check /not-found 404
