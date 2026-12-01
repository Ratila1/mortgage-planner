FROM gradle:9.2.1-jdk25 AS build
WORKDIR /workspace
COPY common-lib ./common-lib
COPY notification-service ./notification-service
WORKDIR /workspace/common-lib
RUN gradle publishToMavenLocal --no-daemon -x test
WORKDIR /workspace/notification-service
RUN gradle bootJar --no-daemon -x test

FROM eclipse-temurin:25-jre
WORKDIR /app
RUN useradd -r -u 1001 app
COPY --from=build /workspace/notification-service/build/libs/*.jar app.jar
USER app
EXPOSE 8093
ENTRYPOINT ["java", "-jar", "app.jar"]