FROM gradle:9.2.1-jdk25 AS build
WORKDIR /app
COPY settings.gradle build.gradle ./
COPY src ./src
RUN gradle bootJar --no-daemon -x test

FROM eclipse-temurin:25-jre
WORKDIR /app
RUN useradd -r -u 1001 app && mkdir -p /data/jwt && chown 1001:1001 /data/jwt
COPY --from=build /app/build/libs/*.jar app.jar
USER app
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "app.jar"]
