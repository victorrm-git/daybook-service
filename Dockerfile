# syntax=docker/dockerfile:1

# ---- Build ----
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B package -DskipTests

# ---- Runtime ----
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 1001 daybook
COPY --from=build /app/target/daybook-service-*.jar app.jar
USER daybook
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
