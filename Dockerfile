FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /app

COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
RUN sed -i 's/\r$//' gradlew && chmod +x gradlew && ./gradlew dependencies --no-daemon

COPY src src
RUN ./gradlew bootJar -x test --no-daemon && rm -f build/libs/*-plain.jar

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S appuser && adduser -S -G appuser appuser
COPY --from=build --chown=appuser:appuser /app/build/libs/*.jar app.jar

USER appuser
EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]
