FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
COPY src/main src/main
ARG OIDC=false
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -DskipTests -Doidc=$OIDC package

FROM quay.io/wildfly/wildfly-ee-10:41.0.1.Final-1-jdk21@sha256:9cc1975b46a6cfc60febab85f5ef64fbb3e783368947c701d773fd447e7c2134 AS server
WORKDIR /opt/jboss
# WildFly 41.0.1 / Jakarta Security 3.2.1 renews tokens with a new principal object.
# Register the newly validated identity once, without first importing the expired cached identity.
COPY --chown=1000:0 src/main/wildfly/PatchOidc.java src/main/wildfly/StableOidcLogin.java /tmp/oidc-patch/
RUN set -eu; \
    mkdir -p /tmp/oidc-patch/classes; \
    javac --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED -d /tmp/oidc-patch/classes /tmp/oidc-patch/PatchOidc.java; \
    modules=$(find /opt/jboss/wildfly/modules -name '*.jar' -printf '%p:'); \
    javac -cp "$modules" -d /tmp/oidc-patch/classes /tmp/oidc-patch/StableOidcLogin.java; \
    java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED -cp /tmp/oidc-patch/classes PatchOidc \
      /opt/jboss/wildfly/modules/system/layers/base/org/wildfly/security/jakarta/security/main/jakarta-security-3.2.1.Final.jar /tmp/oidc-patch/classes; \
    rm -rf /tmp/oidc-patch
# WildFly 41.0.1 provides Kafka 4.2.1. Reevaluate this patch when upgrading WildFly.
ADD --checksum=sha256:109b6c65c134fd65a424563c8377510f4d42e278e9fef0961d0450173e65496a --chown=1000:0 --chmod=0644 https://repo.maven.apache.org/maven2/org/apache/kafka/kafka-clients/4.2.2/kafka-clients-4.2.2.jar /opt/jboss/wildfly/modules/system/layers/base/org/apache/kafka/client/main/
RUN cd wildfly/modules/system/layers/base/org/apache/kafka/client/main \
    && test -s kafka-clients-4.2.2.jar \
    && grep -Fq 'path="kafka-clients-4.2.1.jar"' module.xml \
    && sed -i 's/kafka-clients-4\.2\.1\.jar/kafka-clients-4.2.2.jar/' module.xml \
    && rm kafka-clients-4.2.1.jar
# Pinned versions for WildFly EE 10. Verify these modules on the next image upgrade.
ADD --checksum=sha256:b530942257fb935f8b2cfaa5f8eb5bd59c555fd8e8d01b8ce98912e077ea606c --chown=1000:0 --chmod=0644 https://repo.maven.apache.org/maven2/com/google/guava/guava/33.7.2-jre/guava-33.7.2-jre.jar /opt/jboss/wildfly/modules/system/layers/base/com/google/guava/main/
ADD --checksum=sha256:58c8e0b813960d2a248e050c353baea73139b48a2ffc55382d42c69707e17325 --chown=1000:0 --chmod=0644 https://repo.maven.apache.org/maven2/at/yawk/lz4/lz4-java/1.11.4/lz4-java-1.11.4.jar /opt/jboss/wildfly/modules/system/layers/base/at/yawk/lz4/lz4-java/main/
ADD --checksum=sha256:4294712aff08eabe2c077a89c6c5b61421ab42f8a5ab367b7cc0ef27aa0c84e1 --chown=1000:0 --chmod=0644 https://repo.maven.apache.org/maven2/org/xerial/snappy/snappy-java/1.1.10.13/snappy-java-1.1.10.13.jar /opt/jboss/wildfly/modules/system/layers/base/org/xerial/snappy/snappy-java/main/
ADD --checksum=sha256:2b6b26c0191ec1f6c65229cbaadc14714066f1602b619420d9d619e42ffb68b7 --chown=1000:0 --chmod=0644 https://repo.maven.apache.org/maven2/com/fasterxml/jackson/core/jackson-core/2.21.10/jackson-core-2.21.10.jar /opt/jboss/wildfly/modules/system/layers/base/com/fasterxml/jackson/core/jackson-core/main/
ADD --checksum=sha256:5cbec414f9ca96c0426fb34ec1620bb5e22e7a1e8c4270105625aaa1da0fa635 --chown=1000:0 --chmod=0644 https://repo.maven.apache.org/maven2/com/fasterxml/jackson/core/jackson-databind/2.21.10/jackson-databind-2.21.10.jar /opt/jboss/wildfly/modules/system/layers/base/com/fasterxml/jackson/core/jackson-databind/main/
# The standalone EJB/JMS client is not used by the server.
RUN set -eu; \
    rm wildfly/bin/client/jboss-client.jar; \
    cd wildfly/modules/system/layers/base; \
    patch_module() ( \
        cd "$1/main"; \
        test -s "$3.jar"; \
        grep -Fq "path=\"$2.jar\"" module.xml; \
        sed -i "s/$2.jar/$3.jar/g" module.xml; \
        grep -Fq "path=\"$3.jar\"" module.xml; \
        rm "$2.jar"; \
    ); \
    patch_module com/google/guava guava-33.0.0-jre guava-33.7.2-jre; \
    patch_module at/yawk/lz4/lz4-java lz4-java-1.11.2 lz4-java-1.11.4; \
    patch_module org/xerial/snappy/snappy-java snappy-java-1.1.10.8 snappy-java-1.1.10.13; \
    patch_module com/fasterxml/jackson/core/jackson-core jackson-core-2.21.5 jackson-core-2.21.10; \
    patch_module com/fasterxml/jackson/core/jackson-databind jackson-databind-2.21.5 jackson-databind-2.21.10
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
