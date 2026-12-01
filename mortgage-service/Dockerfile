FROM gradle:9.2.1-jdk25 AS build
WORKDIR /workspace
COPY common-lib ./common-lib
COPY mortgage-service ./mortgage-service
WORKDIR /workspace/common-lib
RUN gradle publishToMavenLocal --no-daemon -x test
WORKDIR /workspace/mortgage-service
RUN gradle bootJar --no-daemon -x test

FROM eclipse-temurin:25-jre
WORKDIR /app
RUN useradd -r -u 1001 app
COPY --from=build /workspace/mortgage-service/build/libs/*.jar app.jar
USER app
EXPOSE 8095
ENTRYPOINT ["java", "-jar", "app.jar"]