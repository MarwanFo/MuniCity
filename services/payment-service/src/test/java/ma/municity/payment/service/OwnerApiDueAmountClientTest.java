package ma.municity.payment.service;

import com.sun.net.httpserver.HttpServer;
import ma.municity.payment.model.FeeAssessment;
import ma.municity.payment.repository.FeeAssessmentRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OwnerApiDueAmountClientTest {
    private static final UUID ID = UUID.fromString("39c8895c-1dfb-4075-80d3-278f3d18a482");
    private final FeeAssessmentRepository assessments = mock(FeeAssessmentRepository.class);
    private HttpServer tax;
    private OwnerApiDueAmountClient client;
    private volatile String response = "[]";

    @BeforeEach
    void startTaxApi() throws IOException {
        tax = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        tax.createContext("/api/v1/taxes/notices", exchange -> {
            try (exchange) {
                if (!"citizenId=c1".equals(exchange.getRequestURI().getQuery())
                        || !"SERVICE_INTERNE".equals(exchange.getRequestHeaders().getFirst("X-Auth-Roles"))
                        || !"payment-service".equals(exchange.getRequestHeaders().getFirst("X-Auth-Sub"))) {
                    exchange.sendResponseHeaders(403, -1);
                    return;
                }
                byte[] body = response.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        tax.start();
        client = new OwnerApiDueAmountClient(assessments, "http://127.0.0.1:" + tax.getAddress().getPort());
    }

    @AfterEach
    void closeTaxApi() { tax.stop(0); }

    private void notice(String citizen, String status) {
        response = """
                [{"id":"%s","reference":"AV-1","citizenId":"%s","status":"%s","totalAmountMad":25.50}]
                """.formatted(ID, citizen, status);
    }

    @Test
    void resolvesPayableNoticeByReferenceOrIdAtTheOwnerAmount() {
        notice("c1", "TO_PAY");
        var due = client.resolve("AV-1", "c1").orElseThrow();
        assertEquals(ID, due.noticeId());
        assertEquals(0, new BigDecimal("25.50").compareTo(due.amountMad()));
        notice("c1", "OVERDUE");
        assertEquals(due, client.resolve(ID.toString(), "c1").orElseThrow());
    }

    @Test
    void rejectsClosedForeignMissingAndMalformedNotices() {
        notice("c1", "PAID");
        assertError("NOTICE_NOT_PAYABLE", "AV-1", "c1");
        notice("c2", "TO_PAY");
        assertTrue(client.resolve("AV-1", "c1").isEmpty());
        assertTrue(client.resolve("absent", "c1").isEmpty());
        response = "[]";
        assertTrue(client.resolve("AV-1", "c1").isEmpty());
        response = "unavailable";
        assertError("SERVICE_UNAVAILABLE", "AV-1", "c1");
    }

    @Test
    void verifiesOwnerAndRegistryStatusForLocalAssessments() {
        FeeAssessment assessment = mock(FeeAssessment.class);
        when(assessments.findByReferenceId("D-1")).thenReturn(Optional.of(assessment));
        when(assessment.getCitizenId()).thenReturn("c1");
        when(assessment.getNetAmountMad()).thenReturn(BigDecimal.TEN);
        assertError("FORBIDDEN", "D-1", "c2");
        when(assessment.getStatus()).thenReturn(FeeAssessment.AssessmentStatus.EN_ATTENTE_REGISTRE_NATIONAL);
        assertError("PENDING_REGISTRY", "D-1", "c1");
        when(assessment.getStatus()).thenReturn(FeeAssessment.AssessmentStatus.CALCULATED);
        assertEquals(new DueAmountClient.Due("D-1", BigDecimal.TEN, null),
                client.resolve("D-1", "c1").orElseThrow());
    }

    private void assertError(String code, String reference, String citizen) {
        var error = assertThrows(PaymentServiceException.class, () -> client.resolve(reference, citizen));
        assertEquals(code, error.getErrorCode());
    }
}
