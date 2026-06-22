# Build context: forum_project/ (thư mục cha của docker/)
FROM eclipse-temurin:21-jdk-alpine AS build

WORKDIR /build

RUN apk add --no-cache maven

COPY backend/pom.xml .
COPY backend/.mvn ./.mvn
COPY backend/mvnw ./
RUN chmod +x mvnw && ./mvnw -B dependency:go-offline -DskipTests || true

COPY backend/src ./src
RUN ./mvnw -B package -DskipTests

FROM eclipse-temurin:21-jre-alpine AS runtime

RUN apk add --no-cache wget \
    && addgroup -S forum && adduser -S forum -G forum

WORKDIR /app

COPY --from=build /build/target/*.jar app.jar
RUN chown forum:forum app.jar

USER forum

EXPOSE 8080

ENV JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0"

HEALTHCHECK --interval=30s --timeout=5s --start-period=90s --retries=3 \
  CMD wget -qO- http://localhost:8080/actuator/health || exit 1

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
