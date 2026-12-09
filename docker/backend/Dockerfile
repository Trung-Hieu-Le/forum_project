# syntax=docker/dockerfile:1
# Build context: repo root (docker compose sets it). Build: docker build -f docker/backend/Dockerfile .

FROM maven:3-eclipse-temurin-25 AS build
WORKDIR /build
COPY backend/pom.xml .
# Maven repository lives in a BuildKit cache: dependencies are downloaded once, not per build.
RUN --mount=type=cache,target=/root/.m2 mvn -B -q dependency:go-offline
COPY backend/src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -B -q package -DskipTests \
    && cp target/*.jar application.jar \
    && java -Djarmode=tools -jar application.jar extract --layers --destination /extracted

FROM eclipse-temurin:25-jre-alpine AS runtime
# Fixed numeric uid so Kubernetes (runAsNonRoot) and volume ownership can refer to it.
RUN addgroup -S -g 10001 forum && adduser -S -u 10001 -G forum forum \
    && mkdir -p /app/uploads/avatars /app/logs \
    && chown -R forum:forum /app
WORKDIR /app
# One image layer per kind of content; application code (the last layer) is the only one that changes often.
COPY --from=build /extracted/dependencies/ ./
COPY --from=build /extracted/spring-boot-loader/ ./
COPY --from=build /extracted/snapshot-dependencies/ ./
COPY --from=build /extracted/application/ ./

USER forum
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75.0" \
    APP_UPLOAD_DIR=/app/uploads
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=90s --retries=3 \
  CMD wget -qO- http://localhost:8080/actuator/health || exit 1
ENTRYPOINT ["java", "-jar", "application.jar"]
