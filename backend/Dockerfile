# Build stage
FROM eclipse-temurin:17-jdk AS build
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN ./mvnw -B -q dependency:go-offline
COPY src src
RUN ./mvnw -B -q package -DskipTests

# Run stage
FROM eclipse-temurin:17-jre
WORKDIR /app
RUN useradd --system --uid 1001 app
COPY --from=build /app/target/money-tracker.war app.war
USER app
EXPOSE 8080
ENV DOCKER_COMPOSE_ENABLED=false
ENTRYPOINT ["java", "-jar", "/app/app.war"]
