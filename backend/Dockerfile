FROM eclipse-temurin:25.0.5.1_2-jdk-noble@sha256:4b8048a40721206a8880e8cd3a6a699fb3d94be4afb5c8ff587bbd8b303149a1 AS build
WORKDIR /build
COPY gradlew gradle.properties settings.gradle.kts build.gradle.kts ./
COPY gradle gradle
# Maven Central sometimes refuses shared build machines for a short while.
RUN for pause in 20 60 0; do \
    ./gradlew --no-daemon --quiet dependencies --configuration runtimeClasspath >/dev/null && exit 0; \
    sleep "$pause"; \
  done; exit 1
COPY src/main src/main
# Tests and style run in CI. This stage only packages.
RUN ./gradlew --no-daemon --quiet bootJar -x spotlessCheck \
  && java -Djarmode=tools -jar build/libs/vehicle-inspector.jar extract --layers --destination layers

FROM eclipse-temurin:25.0.5.1_2-jre-noble@sha256:e1f573688f5faf6da5726c0edc3a52bfd8b160f512532ba3aa5a37a79d5c9ffb
# The base image can be older than the newest security fixes.
RUN apt-get update -qq -o APT::Update::Error-Mode=any && apt-get upgrade -qq --yes && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=build /build/layers/dependencies/ ./
COPY --from=build /build/layers/spring-boot-loader/ ./
COPY --from=build /build/layers/snapshot-dependencies/ ./
COPY --from=build /build/layers/application/ ./
ENV SERVER_ADDRESS=0.0.0.0 TZ=UTC
USER 10001:10001
EXPOSE 8180
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-XX:+ExitOnOutOfMemoryError", "-jar", "vehicle-inspector.jar"]
