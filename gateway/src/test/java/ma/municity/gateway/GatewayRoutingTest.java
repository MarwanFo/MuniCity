package ma.municity.gateway;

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

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayRoutingTest {

    private static HttpServer mockCoreServer;
    private static HttpServer mockTaxServer;
    private static int unavailablePort;

    @Autowired
    private WebTestClient webTestClient;

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) throws IOException {
        mockCoreServer = startMockServer(200, "core-ok");
        mockTaxServer = startMockServer(200, "tax-ok");
        unavailablePort = findClosedPort();

        registry.add("CONSUL_ENABLED", () -> "false");
        registry.add("CONSUL_CONFIG_ENABLED", () -> "false");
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
    }

    @Test
    void routesCoreAndPropagatesCorrelationAndAuthorization() {
        webTestClient.get()
                .uri("/municity/rendez-vous")
                .header("Authorization", "Bearer test-jwt-token")
                .header("X-Correlation-ID", "demo-corr-007")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals("X-Correlation-ID", "demo-corr-007")
                .expectBody(String.class)
                .value(body -> assertThat(body).contains("core-ok|Bearer test-jwt-token|demo-corr-007"));
    }

    @Test
    void generatesCorrelationIdWhenMissingOrInvalid() {
        webTestClient.get()
                .uri("/api/v1/taxpayers/cit-42/eligibility")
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
                .expectStatus().isNotFound()
                .expectHeader().exists("X-Correlation-ID");
    }

    @Test
    void returns5xxWhenBackendInstanceIsUnavailable() {
        webTestClient.get()
                .uri("/api/v1/payments/pay-1001")
                .exchange()
                .expectStatus().is5xxServerError()
                .expectHeader().exists("X-Correlation-ID");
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

