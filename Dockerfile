FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src src
RUN mvn -q -B package

# Debian/Ubuntu based on purpose: the native embedding and parser libraries need glibc, so not alpine.
FROM eclipse-temurin:17-jre
RUN useradd --system app && mkdir /cache && chown app /cache
COPY --from=build /src/target/codebase-assistant.jar /app/app.jar
USER app
EXPOSE 8085
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
