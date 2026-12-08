FROM --platform=$BUILDPLATFORM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml ./
RUN mvn -B -ntp dependency:go-offline
COPY src ./src
# package 단계에서 테스트를 실행한다.
RUN mvn -B -ntp package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/target/lib ./lib
COPY --from=build /src/target/agent/opentelemetry-javaagent.jar ./
COPY --from=build /src/target/app.jar ./
ENV APP_HOST=0.0.0.0 OTEL_EXPORTER_OTLP_PROTOCOL=http/protobuf OTEL_METRICS_EXPORTER=none OTEL_LOGS_EXPORTER=none
USER 1000:1000
EXPOSE 8082
ENTRYPOINT ["java", "-javaagent:opentelemetry-javaagent.jar", "-jar", "app.jar"]
