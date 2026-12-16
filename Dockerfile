# Build the executable Spring Boot application.
FROM maven:3.9-eclipse-temurin-21 AS build

WORKDIR /workspace

COPY pom.xml ./
COPY src/ ./src/

# CI runs the complete test suite separately.
# The image build packages the application without running tests again.
RUN mvn --batch-mode --no-transfer-progress -Dmaven.test.skip=true package

# Runtime image contains only the packaged application and Java 21 JRE.
FROM eclipse-temurin:21-jre

WORKDIR /app

RUN set -eux; \
    for attempt in 1 2 3 4 5; do \
        rm -rf /var/lib/apt/lists/*; \
        if apt-get update; then break; fi; \
        if [ "$attempt" -eq 5 ]; then exit 1; fi; \
        sleep $((attempt * 10)); \
    done; \
    apt-get install -y --no-install-recommends curl; \
    rm -rf /var/lib/apt/lists/*

ENV SERVER_PORT=8084

COPY --from=build --chown=10001:10001 /workspace/target/ai-service-*.jar /app/app.jar

# Run as a non-root numeric user.
USER 10001:10001

EXPOSE 8084

HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=6 \
    CMD curl --fail --silent http://localhost:8084/actuator/health/readiness || exit 1

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
