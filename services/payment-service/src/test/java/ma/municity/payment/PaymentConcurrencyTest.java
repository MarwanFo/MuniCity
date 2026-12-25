package ma.municity.payment;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import ma.municity.payment.model.PaymentTransaction;
import ma.municity.payment.repository.PaymentTransactionRepository;
import ma.municity.payment.service.DueAmountClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class PaymentConcurrencyTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PaymentTransactionRepository paymentRepository;

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("CONSUL_ENABLED", () -> "false");
        registry.add("spring.datasource.url", () -> "jdbc:h2:mem:payment_b14_db;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("municity.exemption.recalculate-fixed-delay-ms", () -> "600000");
    }

    @TestConfiguration
    static class StubDueAmountConfig {
        @Bean
        @Primary
        DueAmountClient stubDueAmountClient() {
            return (ref, citizenId) -> {
                if ("avis-2026-0042".equals(ref)) {
                    return Optional.of(new DueAmountClient.Due(ref, new BigDecimal("250.00"), java.util.UUID.randomUUID()));
                }
                if ("avis-2026-0099".equals(ref)) {
                    return Optional.of(new DueAmountClient.Due(ref, new BigDecimal("400.00"), java.util.UUID.randomUUID()));
                }
                return Optional.empty();
            };
        }
    }

    @Test
    void twoSimultaneousCallsWithSameIdempotencyKeyProduceOnePaymentAndOneReceipt() throws Exception {
        String key = "idem-concurrent-0042";
        String body = """
                {
                  "referenceId": "avis-2026-0042",
                  "citizenId": "cit-42",
                  "method": "CASH",
                  "currency": "MAD"
                }
                """;

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        Callable<MvcResult> call = () -> {
            ready.countDown();
            start.await();
            return mockMvc.perform(post("/api/v1/payments")
                            .header("Idempotency-Key", key)
                            .header("X-Auth-Sub", "sub-regisseur")
                            .header("X-Auth-Roles", "REGISSEUR")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andReturn();
        };

        Future<MvcResult> f1 = pool.submit(call);
        Future<MvcResult> f2 = pool.submit(call);
        ready.await();
        start.countDown();

        MvcResult r1 = f1.get();
        MvcResult r2 = f2.get();
        pool.shutdown();

        assertTrue(r1.getResponse().getStatus() == 201 || r1.getResponse().getStatus() == 200);
        assertTrue(r2.getResponse().getStatus() == 201 || r2.getResponse().getStatus() == 200);

        JsonNode j1 = objectMapper.readTree(r1.getResponse().getContentAsString());
        JsonNode j2 = objectMapper.readTree(r2.getResponse().getContentAsString());
        assertEquals(j1.get("paymentId").asString(), j2.get("paymentId").asString());
        assertEquals(j1.get("receiptNumber").asString(), j2.get("receiptNumber").asString());
        assertEquals(250.0, j1.get("amount").asDouble());
        assertEquals("PAID", j1.get("status").asString());

        List<PaymentTransaction> stored = paymentRepository.findByCitizenIdOrderByCreatedAtDesc("cit-42");
        assertEquals(1, stored.size());

        // PDF receipt generated and starts with %PDF-
        String paymentId = j1.get("paymentId").asString();
        byte[] pdfBytes = mockMvc.perform(get("/api/v1/payments/" + paymentId + "/receipt.pdf")
                        .header("X-Auth-Sub", "sub-cit-42")
                        .header("X-Auth-Citizen-Id", "cit-42")
                        .header("X-Auth-Roles", "CITOYEN"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn().getResponse().getContentAsByteArray();
        assertTrue(new String(pdfBytes, 0, 5, StandardCharsets.US_ASCII).startsWith("%PDF-"));

        // Reusing same Idempotency-Key with different payload → 409 IDEMPOTENCY_CONFLICT
        mockMvc.perform(post("/api/v1/payments")
                        .header("Idempotency-Key", key)
                        .header("X-Auth-Sub", "sub-regisseur")
                        .header("X-Auth-Roles", "REGISSEUR")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.replace("CASH", "CARD_SIMULATED")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("IDEMPOTENCY_CONFLICT"));

        // New key for already-paid reference → 409 ALREADY_PAID
        mockMvc.perform(post("/api/v1/payments")
                        .header("Idempotency-Key", "idem-second-key-0042")
                        .header("X-Auth-Sub", "sub-regisseur")
                        .header("X-Auth-Roles", "REGISSEUR")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("ALREADY_PAID"));
    }

    @Test
    void filtersPortalHistoryAndRejectsAnotherCitizensRequest() throws Exception {
        mockMvc.perform(get("/api/v1/payments").param("citizenId", "cit-42")
                        .header("X-Auth-Roles", "CITOYEN")
                        .header("X-Auth-Citizen-Id", "cit-99"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/payments")
                        .header("X-Auth-Roles", "INSTRUCTEUR")
                        .header("X-Auth-Citizen-Id", "cit-42"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/payments").param("citizenId", "without-payments")
                        .header("X-Auth-Roles", "SERVICE_INTERNE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void enforcesPermissionsMissingKeyAndServesDesignSystemUi() throws Exception {
        mockMvc.perform(post("/api/v1/payments")
                        .header("X-Auth-Roles", "REGISSEUR")
                        .header("Idempotency-Key", "a".repeat(129))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"referenceId":"avis-2026-0099","citizenId":"cit-99","method":"CASH","currency":"MAD"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));

        // Missing Idempotency-Key → 400 VALIDATION_ERROR
        mockMvc.perform(post("/api/v1/payments")
                        .header("X-Auth-Sub", "sub-regisseur")
                        .header("X-Auth-Roles", "REGISSEUR")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "referenceId": "avis-2026-0099",
                                  "citizenId": "cit-99",
                                  "method": "CASH",
                                  "currency": "MAD"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));

        // CITOYEN cannot pay in CASH → 403 FORBIDDEN
        mockMvc.perform(post("/api/v1/payments")
                        .header("Idempotency-Key", "idem-cit-cash")
                        .header("X-Auth-Sub", "sub-cit-99")
                        .header("X-Auth-Citizen-Id", "cit-99")
                        .header("X-Auth-Roles", "CITOYEN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "referenceId": "avis-2026-0099",
                                  "citizenId": "cit-99",
                                  "method": "CASH",
                                  "currency": "MAD"
                                }
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("FORBIDDEN"));

        mockMvc.perform(get("/api/v1/payments/ui/index.html")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/payments/ui/payments.css")).andExpect(status().isOk());
    }
}

