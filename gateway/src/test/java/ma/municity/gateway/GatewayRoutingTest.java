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
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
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
class GatewayRoutingTest {

    private static HttpServer mockCoreServer;
    private static HttpServer mockTaxServer;
    private static HttpServer mockJwksServer;
    private static RSAKey rsaJwk;
    private static int unavailablePort;

    @Autowired
    private WebTestClient webTestClient;

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) throws Exception {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
        gen.initialize(2048);
        KeyPair kp = gen.generateKeyPair();
        rsaJwk = new RSAKey.Builder((RSAPublicKey) kp.getPublic())
                .privateKey((RSAPrivateKey) kp.getPrivate())
                .keyID("b07-test-kid")
                .build();

        mockJwksServer = startJwksServer(new JWKSet(rsaJwk.toPublicJWK()).toString());
        mockCoreServer = startMockServer(200, "core-ok");
        mockTaxServer = startMockServer(200, "tax-ok");
        unavailablePort = findClosedPort();

        registry.add("CONSUL_ENABLED", () -> "false");
        registry.add("CONSUL_CONFIG_ENABLED", () -> "false");
        registry.add("KEYCLOAK_JWKS_URI", () -> "http://127.0.0.1:" + mockJwksServer.getAddress().getPort() + "/certs");
        registry.add("CORE_ROUTE_URI", () -> "http://127.0.0.1:" + mockCoreServer.getAddress().getPort());
        registry.add("TAX_ROUTE_URI", () -> "http://127.0.0.1:" + mockTaxServer.getAddress().getPort());
        registry.add("PAYMENT_ROUTE_URI", () -> "http://127.0.0.1:" + unavailablePort);
        registry.add("NOTIFICATION_ROUTE_URI", () -> "http://127.0.0.1:" + unavailablePort);
        registry.add("NOTIFICATION_WS_URI", () -> "ws://127.0.0.1:" + unavailablePort);
    }

    @AfterAll
    static void stopServers() {
        if (mockCoreServer != null) mockCoreServer.stop(0);
        if (mockTaxServer != null) mockTaxServer.stop(0);
        if (mockJwksServer != null) mockJwksServer.stop(0);
    }

    @Test
    void routesCoreAndPropagatesCorrelationAndAuthorization() throws Exception {
        String token = signToken("sub-core-1", "cit-42", List.of("CITOYEN"));
        webTestClient.get()
                .uri("/municity/rendez-vous")
                .header("Authorization", "Bearer " + token)
                .header("X-Correlation-ID", "demo-corr-007")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals("X-Correlation-ID", "demo-corr-007")
                .expectBody(String.class)
                .value(body -> assertThat(body).contains("core-ok|Bearer " + token + "|demo-corr-007"));
    }

    @Test
    void generatesCorrelationIdWhenMissingOrInvalid() throws Exception {
        String token = signToken("sub-routing-1", "cit-42", List.of("CITOYEN"));
        webTestClient.get()
                .uri("/api/v1/taxpayers/cit-42/eligibility")
                .header("Authorization", "Bearer " + token)
                .header("X-Correlation-ID", "invalid header with spaces!")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().value("X-Correlation-ID", id ->
                        assertThat(id).matches("^[0-9a-fA-F-]{36}$"))
                .expectBody(String.class)
                .value(body -> assertThat(body).startsWith("tax-ok|"));
    }

    @Test
    void returns404ForUnknownRoute() {
        webTestClient.get()
                .uri("/api/v1/unknown-service/resource")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().exists("X-Correlation-ID");

        webTestClient.get()
                .uri("/unknown-public-page")
                .exchange()
                .expectStatus().isNotFound()
                .expectHeader().exists("X-Correlation-ID");
    }

    @Test
    void returns5xxWhenBackendInstanceIsUnavailable() throws Exception {
        String token = signToken("sub-routing-2", "cit-42", List.of("CITOYEN"));
        webTestClient.get()
                .uri("/api/v1/payments/pay-1001")
                .header("Authorization", "Bearer " + token)
                .exchange()
                .expectStatus().is5xxServerError()
                .expectHeader().exists("X-Correlation-ID");
    }

    private static String signToken(String sub, String citizenId, List<String> roles) throws Exception {
        Instant now = Instant.now();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(sub)
                .audience(List.of("municity-api"))
                .claim("citizenId", citizenId)
                .claim("realm_access", Map.of("roles", roles))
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

    private static HttpServer startMockServer(int status, String prefix) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String auth = exchange.getRequestHeaders().getFirst("Authorization");
            String corr = exchange.getRequestHeaders().getFirst("X-Correlation-ID");
            String payload = prefix + "|" + (auth == null ? "" : auth) + "|" + (corr == null ? "" : corr);
            byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();
        return server;
    }

    private static int findClosedPort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            return socket.getLocalPort();
        }
    }
}
