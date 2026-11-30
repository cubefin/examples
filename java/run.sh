#!/bin/sh
set -eu
cd "$(dirname "$0")"
mkdir -p .deps
fetch() {
    [ -s ".deps/$2" ] && return
    curl -fsSL --retry 2 "https://repo.maven.apache.org/maven2/io/opentelemetry/$1/$2" -o ".deps/$2.part"
    mv ".deps/$2.part" ".deps/$2"
}
agent=opentelemetry-javaagent-2.23.0.jar
fetch javaagent/opentelemetry-javaagent/2.23.0 "$agent"
fetch opentelemetry-api/1.57.0 opentelemetry-api-1.57.0.jar
fetch opentelemetry-context/1.57.0 opentelemetry-context-1.57.0.jar
fetch opentelemetry-common/1.57.0 opentelemetry-common-1.57.0.jar
if [ "${1:-}" = "--download-only" ]; then
    exit 0
fi
export OTEL_EXPORTER_OTLP_PROTOCOL=http/protobuf
export OTEL_METRICS_EXPORTER=none OTEL_LOGS_EXPORTER=none
exec java "-javaagent:.deps/$agent" -cp '.deps/opentelemetry-api-1.57.0.jar:.deps/opentelemetry-context-1.57.0.jar:.deps/opentelemetry-common-1.57.0.jar' App.java
