FROM --platform=$BUILDPLATFORM eclipse-temurin:21-jdk AS build
WORKDIR /app
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*
COPY run.sh App.java ./
RUN sh run.sh --download-only && javac -cp '.deps/*' App.java

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/.deps ./.deps
COPY --from=build /app/App.class ./
ENV APP_HOST=0.0.0.0 OTEL_EXPORTER_OTLP_PROTOCOL=http/protobuf OTEL_METRICS_EXPORTER=none OTEL_LOGS_EXPORTER=none
USER 1000:1000
EXPOSE 8082
ENTRYPOINT ["java", "-javaagent:.deps/opentelemetry-javaagent-2.23.0.jar", "-cp", ".:.deps/*", "App"]
