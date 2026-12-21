# syntax=docker/dockerfile:1

# ---- Stage 1: build the jar with Maven -------------------------------------
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
# Download dependencies first so this layer is cached between code changes.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q -DskipTests package \
 && java -Djarmode=layertools -jar target/ai-code-review-platform.jar extract --destination /layers

# ---- Stage 2: small runtime image, no build tools, non-root user -----------
FROM eclipse-temurin:17-jre-jammy
RUN groupadd --gid 10001 app \
 && useradd --uid 10001 --gid app --no-create-home --shell /usr/sbin/nologin app \
 && mkdir -p /data \
 && chown app:app /data
WORKDIR /app
# Spring Boot layers, least-changing first, so code changes only rebuild the last layer.
COPY --from=build /layers/dependencies/ ./
COPY --from=build /layers/spring-boot-loader/ ./
COPY --from=build /layers/snapshot-dependencies/ ./
COPY --from=build /layers/application/ ./

USER 10001
ENV DB_PATH=/data/codereview.db \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
