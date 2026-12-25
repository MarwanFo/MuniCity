FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
COPY src/main src/main
ARG OIDC=false
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -DskipTests -Doidc=$OIDC package

FROM quay.io/wildfly/wildfly-ee-10:41.0.1.Final-1-jdk21@sha256:9cc1975b46a6cfc60febab85f5ef64fbb3e783368947c701d773fd447e7c2134 AS server
WORKDIR /opt/jboss
# WildFly 41.0.1 fournit Kafka 4.2.1. Réévaluer ce correctif au changement de distribution.
ADD --checksum=sha256:109b6c65c134fd65a424563c8377510f4d42e278e9fef0961d0450173e65496a --chown=1000:0 --chmod=0644 https://repo.maven.apache.org/maven2/org/apache/kafka/kafka-clients/4.2.2/kafka-clients-4.2.2.jar /opt/jboss/wildfly/modules/system/layers/base/org/apache/kafka/client/main/
RUN cd wildfly/modules/system/layers/base/org/apache/kafka/client/main \
    && test -s kafka-clients-4.2.2.jar \
    && grep -Fq 'path="kafka-clients-4.2.1.jar"' module.xml \
    && sed -i 's/kafka-clients-4\.2\.1\.jar/kafka-clients-4.2.2.jar/' module.xml \
    && rm kafka-clients-4.2.1.jar
COPY --from=build /build/target/postgresql.jar target/postgresql.jar
COPY src/main/wildfly/configure.cli .
RUN cp wildfly/standalone/configuration/standalone.xml wildfly/standalone/configuration/standalone-municity.xml \
    && wildfly/bin/jboss-cli.sh --file=configure.cli \
    && rm -rf wildfly/standalone/configuration/standalone_xml_history wildfly/standalone/tmp wildfly/standalone/log

FROM eclipse-temurin:21-jre-jammy
ENV JBOSS_HOME=/opt/jboss/wildfly
ENV MUNICITY_PIECES_DIR=/var/lib/municity/pieces
WORKDIR /opt/jboss
COPY --from=server /opt/jboss/wildfly/ wildfly/
COPY --from=build /build/target/municity.war wildfly/standalone/deployments/
RUN chown -R 1000:1000 wildfly/standalone \
    && install -d -m 0700 -o 1000 -g 1000 "$MUNICITY_PIECES_DIR"
USER 1000:1000
EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=3 \
    CMD curl -fsS --max-time 4 http://127.0.0.1:9990/health/ready | grep -q '"municity-db"'
CMD ["wildfly/bin/standalone.sh", "-c", "standalone-municity.xml", "-b", "0.0.0.0"]
