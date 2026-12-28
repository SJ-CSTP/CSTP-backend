FROM --platform=$BUILDPLATFORM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
COPY api/build.gradle api/
COPY report/build.gradle report/
RUN ./gradlew --no-daemon :api:dependencies --configuration runtimeClasspath >/dev/null
COPY report/src/main report/src/main
COPY api/src/main api/src/main
RUN ./gradlew --no-daemon :api:bootJar

FROM eclipse-temurin:21-jre
RUN useradd --system --no-create-home app
COPY --from=build /src/api/build/libs/api-*.jar /app/app.jar
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=60", "-Djava.awt.headless=true", "-jar", "/app/app.jar"]
