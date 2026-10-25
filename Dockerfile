# syntax=docker/dockerfile:1

# ─────────────────────────────────────────────────────────────────────────
# STAGE 1 — Build
# Assumes a standard Maven layout (pom.xml at repo root) with the Maven
# Wrapper (mvnw/.mvn/) committed, which is the Spring Initializr default.
# ─────────────────────────────────────────────────────────────────────────
FROM eclipse-temurin:25-jdk-alpine AS build
WORKDIR /app

# Copy dependency descriptors first so Docker can cache the dependency-
# download layer separately from your source code.
COPY mvnw .
COPY .mvn/ .mvn/
COPY pom.xml .
RUN chmod +x mvnw && ./mvnw -B dependency:go-offline

COPY src/ src/
RUN ./mvnw -B clean package -DskipTests

# Spring Boot 4.1 REMOVED the old -Djarmode=layertools mode entirely — this
# is the current replacement. Note --destination needs a double dash (a
# single dash here silently does the wrong thing rather than erroring).
RUN java -Djarmode=tools -jar target/*.jar extract --layers --destination extracted

# ─────────────────────────────────────────────────────────────────────────
# STAGE 2 — Runtime
# ─────────────────────────────────────────────────────────────────────────
FROM eclipse-temurin:25-jre-alpine AS runtime

RUN addgroup -S app && adduser -S app -G app
WORKDIR /app
USER app

COPY --from=build --chown=app:app /app/extracted/dependencies/ ./
COPY --from=build --chown=app:app /app/extracted/spring-boot-loader/ ./
COPY --from=build --chown=app:app /app/extracted/snapshot-dependencies/ ./
COPY --from=build --chown=app:app /app/extracted/application/ ./

EXPOSE 8080

ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:InitialRAMPercentage=50.0"

# Relies on /actuator/health being public (SecurityEndpoints.PUBLIC_URLS)
HEALTHCHECK --interval=30s --timeout=5s --start-period=40s --retries=3 \
    CMD wget -q -O /dev/null http://localhost:8080/actuator/health || exit 1

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS org.springframework.boot.loader.launch.JarLauncher"]
