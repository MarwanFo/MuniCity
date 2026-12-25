FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
COPY src/main src/main
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -DskipTests package

FROM eclipse-temurin:21-jre-alpine
RUN apk upgrade --no-cache busybox busybox-binsh ssl_client libcrypto3 libssl3 openssl sqlite-libs
WORKDIR /app
RUN addgroup -g 1000 -S municity && adduser -u 1000 -S municity -G municity
COPY --from=build /build/target/municity-gateway.jar /app/municity-gateway.jar
RUN chown -R 1000:1000 /app
USER 1000:1000
EXPOSE 8090
HEALTHCHECK --interval=15s --timeout=5s --start-period=30s --retries=3 \
    CMD wget -q --spider http://127.0.0.1:8090/actuator/health || exit 1
ENTRYPOINT ["java", "-jar", "/app/municity-gateway.jar"]

