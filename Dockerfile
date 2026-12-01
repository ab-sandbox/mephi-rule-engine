# syntax=docker/dockerfile:1

# Build stage
FROM maven:3.9-eclipse-temurin-21 AS build

WORKDIR /build

COPY pom.xml .
COPY config/ config/
COPY src/ src/

RUN --mount=type=cache,target=/root/.m2 \
    mvn --batch-mode --no-transfer-progress clean verify

# Runtime stage
FROM eclipse-temurin:21-jre AS runtime

WORKDIR /app

COPY --from=build /build/target/rule-engine.jar .
COPY examples/ examples/

USER 10001:10001

ENTRYPOINT ["java", "-jar", "/app/rule-engine.jar"]

CMD ["examples/discount.rules", "examples/context.json"]
