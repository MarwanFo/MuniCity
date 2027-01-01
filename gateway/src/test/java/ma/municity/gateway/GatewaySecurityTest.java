package ma.municity.gateway;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewaySecurityTest {

    private static HttpServer mockBackend;
    private static HttpServer mockJwksServer;
    private static RSAKey rsaJwk;

    @Autowired
    private WebTestClient webTestClient;

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) throws Exception {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
        gen.initialize(2048);
        KeyPair kp = gen.generateKeyPair();
        rsaJwk = new RSAKey.Builder((RSAPublicKey) kp.getPublic())
                .privateKey((RSAPrivateKey) kp.getPrivate())
                .keyID("b08-test-kid")
                .build();

        mockJwksServer = startJwksServer(new JWKSet(rsaJwk.toPublicJWK()).toString());
        mockBackend = startBackendEchoServer();

        String backendUri = "http://127.0.0.1:" + mockBackend.getAddress().getPort();
        registry.add("CONSUL_ENABLED", () -> "false");
        registry.add("CONSUL_CONFIG_ENABLED", () -> "false");
        registry.add("KEYCLOAK_JWKS_URI", () -> "http://127.0.0.1:" + mockJwksServer.getAddress().getPort() + "/certs");
        registry.add("CORE_ROUTE_URI", () -> backendUri);
        registry.add("TAX_ROUTE_URI", () -> backendUri);
        registry.add("PAYMENT_ROUTE_URI", () -> backendUri);
        registry.add("NOTIFICATION_ROUTE_URI", () -> backendUri);
        registry.add("RATE_LIMIT_ENABLED", () -> "true");
        registry.add("RATE_LIMIT_RPM", () -> "100");
    }

    @AfterAll
    static void stopServers() {
        if (mockBackend != null) mockBackend.stop(0);
        if (mockJwksServer != null) mockJwksServer.stop(0);
    }

    @Test
    void rejectsMissingExpiredAndWrongAudienceTokensWith401() throws Exception {
        // 1. Missing token
        webTestClient.get()
                .uri("/api/v1/taxpayers/cit-42/eligibility")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().exists("X-Correlation-ID")
                .expectHeader().valueEquals("X-Content-Type-Options", "nosniff")
                .expectBody()
                .jsonPath("$.status").isEqualTo(401)
                .jsonPath("$.error").isEqualTo("UNAUTHORIZED");

        // 2. Expired token
        String expired = signToken("sub-exp", "cit-42", List.of("municity-api"), List.of("CITOYEN"), -120);
        webTestClient.get()
                .uri("/api/v1/taxpayers/cit-42/eligibility")
                .header("Authorization", "Bearer " + expired)
                .exchange()
                .expectStatus().isUnauthorized();

        // 3. Wrong audience
        String wrongAud = signToken("sub-aud", "cit-42", List.of("other-service"), List.of("CITOYEN"), 300);
        webTestClient.get()
                .uri("/api/v1/taxpayers/cit-42/eligibility")
                .header("Authorization", "Bearer " + wrongAud)
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void enforcesRbacOwnershipAndStripsSpoofedHeaders() throws Exception {
        String citizen42 = signToken("sub-cit-42", "cit-42", List.of("municity-api"), List.of("CITOYEN"), 300);

        // Cross-citizen access blocked with 403
        webTestClient.get()
                .uri("/api/v1/taxpayers/cit-99/eligibility")
                .header("Authorization", "Bearer " + citizen42)
                .exchange()
                .expectStatus().isForbidden()
                .expectBody()
                .jsonPath("$.status").isEqualTo(403)
                .jsonPath("$.error").isEqualTo("FORBIDDEN");

        // Wrong role for payments (TECHNICIEN_VOIRIE cannot access /api/v1/payments/**)
        String voirie = signToken("sub-voirie", null, List.of("municity-api"), List.of("TECHNICIEN_VOIRIE"), 300);
        webTestClient.get()
                .uri("/api/v1/payments")
                .header("Authorization", "Bearer " + voirie)
                .exchange()
                .expectStatus().isForbidden();
        webTestClient.get()
                .uri("/api/v1/payments/pay-1001")
                .header("Authorization", "Bearer " + voirie)
                .exchange()
                .expectStatus().isForbidden();

        // Own resource allowed & spoofed X-Auth-Roles header stripped/replaced
        webTestClient.get()
                .uri("/api/v1/taxpayers/cit-42/eligibility")
                .header("Authorization", "Bearer " + citizen42)
                .header("X-Auth-Roles", "ADMIN")
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class)
                .value(body -> assertThat(body)
                        .contains("sub=sub-cit-42")
                        .contains("citizen=cit-42")
                        .contains("roles=CITOYEN")
                        .doesNotContain("ADMIN"));

        // S2S client_credentials token with SERVICE_INTERNE allowed
        String s2s = signS2SToken("sub-core-s2s", List.of("municity-api"), "SERVICE_INTERNE");
        webTestClient.get()
                .uri("/api/v1/taxpayers/cit-99/eligibility")
                .header("Authorization", "Bearer " + s2s)
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class)
                .value(body -> assertThat(body).contains("roles=SERVICE_INTERNE"));
    }

    @Test
    void enforces100RequestsPerMinutePerUserAndIsolatesTwoUsers() throws Exception {
        String userA = signToken("sub-rate-user-a", "cit-42", List.of("municity-api"), List.of("CITOYEN"), 300);
        String userB = signToken("sub-rate-user-b", "cit-99", List.of("municity-api"), List.of("CITOYEN"), 300);

        for (int i = 1; i <= 100; i++) {
            webTestClient.get()
                    .uri("/api/v1/taxpayers/cit-42/eligibility")
                    .header("Authorization", "Bearer " + userA)
                    .exchange()
                    .expectStatus().isOk()
                    .expectHeader().valueEquals("X-RateLimit-Limit", "100");
        }

        // 101st request for User A → 429 Too Many Requests with Retry-After
        webTestClient.get()
                .uri("/api/v1/taxpayers/cit-42/eligibility")
                .header("Authorization", "Bearer " + userA)
                .exchange()
                .expectStatus().isEqualTo(429)
                .expectHeader().exists("Retry-After")
                .expectBody()
                .jsonPath("$.status").isEqualTo(429)
                .jsonPath("$.error").isEqualTo("RATE_LIMIT_EXCEEDED");

        // User B remains unaffected (1st request → 200 OK)
        webTestClient.get()
                .uri("/api/v1/taxpayers/cit-99/eligibility")
                .header("Authorization", "Bearer " + userB)
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals("X-RateLimit-Remaining", "99");
    }

    private static String signToken(String sub, String citizenId, List<String> aud, List<String> roles, long ttlSec)
            throws Exception {
        Instant now = Instant.now();
        JWTClaimsSet.Builder builder = new JWTClaimsSet.Builder()
                .subject(sub)
                .audience(aud)
                .claim("realm_access", Map.of("roles", roles))
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(ttlSec)));
        if (citizenId != null) {
            builder.claim("citizenId", citizenId);
        }
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(rsaJwk.getKeyID()).type(JOSEObjectType.JWT).build(),
                builder.build());
        jwt.sign(new RSASSASigner(rsaJwk));
        return jwt.serialize();
    }

    private static String signS2SToken(String sub, List<String> aud, String apiRole) throws Exception {
        Instant now = Instant.now();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(sub)
                .audience(aud)
                .claim("resource_access", Map.of("municity-api", Map.of("roles", List.of(apiRole))))
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(300)))
                .build();
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(rsaJwk.getKeyID()).type(JOSEObjectType.JWT).build(),
                claims);
        jwt.sign(new RSASSASigner(rsaJwk));
        return jwt.serialize();
    }

    private static HttpServer startJwksServer(String jwksJson) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/certs", exchange -> {
            byte[] bytes = jwksJson.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();
        return server;
    }

    private static HttpServer startBackendEchoServer() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String sub = exchange.getRequestHeaders().getFirst("X-Auth-Sub");
            String cit = exchange.getRequestHeaders().getFirst("X-Auth-Citizen-Id");
            String roles = exchange.getRequestHeaders().getFirst("X-Auth-Roles");
            String body = "sub=" + sub + "|citizen=" + cit + "|roles=" + roles;
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();
        return server;
    }
}

