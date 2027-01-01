package ma.municity.payment;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import ma.municity.payment.model.PaymentOutboxEvent;
import ma.municity.payment.model.PaymentOutboxEvent.OutboxStatus;
import ma.municity.payment.repository.PaymentOutboxRepository;
import ma.municity.payment.service.DueAmountClient;
import ma.municity.payment.service.PaymentOutboxService;
import ma.municity.payment.service.TaxPaidNotifier;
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
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class RefundAndReconciliationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PaymentOutboxService outboxService;

    @Autowired
    private PaymentOutboxRepository outboxRepository;

    @Autowired
    private ToggleableTaxPaidNotifier notifier;

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("CONSUL_ENABLED", () -> "false");
        registry.add("spring.datasource.url", () -> "jdbc:h2:mem:payment_b15_db;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("municity.exemption.recalculate-fixed-delay-ms", () -> "600000");
    }

    @TestConfiguration
    static class TestBeansConfig {
        @Bean
        @Primary
        DueAmountClient dueAmountClient() {
            return (ref, cit) -> {
                if ("avis-b15-1".equals(ref)) return Optional.of(new DueAmountClient.Due(ref, new BigDecimal("250.00"), java.util.UUID.randomUUID()));
                if ("avis-b15-2".equals(ref)) return Optional.of(new DueAmountClient.Due(ref, new BigDecimal("400.00"), java.util.UUID.randomUUID()));
                return Optional.empty();
            };
        }

        @Bean
        @Primary
        ToggleableTaxPaidNotifier toggleableTaxPaidNotifier() {
            return new ToggleableTaxPaidNotifier();
        }
    }

    static class ToggleableTaxPaidNotifier implements TaxPaidNotifier {
        final AtomicBoolean fail = new AtomicBoolean(false);
        final AtomicInteger sentCount = new AtomicInteger(0);

        @Override
        public void publish(PaymentOutboxEvent event) {
            if (fail.get()) {
                throw new RuntimeException("Broker temporarily unreachable");
            }
            sentCount.incrementAndGet();
        }
    }

    @Test
    void capsRefundToPaidAmountReconcilesDailyBalanceAndReplaysOutboxIdempotently() throws Exception {
        notifier.fail.set(true);

        // 1. Collect 250.00 CASH and 400.00 CARD_SIMULATED
        MvcResult p1Res = mockMvc.perform(post("/api/v1/payments")
                        .header("Idempotency-Key", "idem-b15-p1")
                        .header("X-Auth-Sub", "sub-reg")
                        .header("X-Auth-Roles", "REGISSEUR")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"referenceId":"avis-b15-1","citizenId":"cit-1","method":"CASH","currency":"MAD"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String p1Id = objectMapper.readTree(p1Res.getResponse().getContentAsString()).get("paymentId").asString();

        mockMvc.perform(post("/api/v1/payments")
                        .header("Idempotency-Key", "idem-b15-p2")
                        .header("X-Auth-Sub", "sub-reg")
                        .header("X-Auth-Roles", "REGISSEUR")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"referenceId":"avis-b15-2","citizenId":"cit-2","method":"CARD_SIMULATED","currency":"MAD"}
                                """))
                .andExpect(status().isCreated());

        // 2. Partial refund 100.00 OK
        mockMvc.perform(post("/api/v1/payments/" + p1Id + "/refund")
                        .header("Idempotency-Key", "idem-ref-1")
                        .header("X-Auth-Sub", "sub-reg")
                        .header("X-Auth-Roles", "REGISSEUR")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amountMad\":100.00,\"reason\":\"Trop perçu\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amountMad").value(100.0));

        mockMvc.perform(post("/api/v1/payments/" + p1Id + "/refund")
                        .header("Idempotency-Key", "idem-ref-1")
                        .header("X-Auth-Roles", "REGISSEUR")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amountMad\":50.00,\"reason\":\"Trop perçu\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("IDEMPOTENCY_CONFLICT"));

        // 3. Refund 200.00 exceeds remaining 150.00 → 409 REFUND_EXCEEDS_PAID
        mockMvc.perform(post("/api/v1/payments/" + p1Id + "/refund")
                        .header("Idempotency-Key", "idem-ref-over")
                        .header("X-Auth-Sub", "sub-reg")
                        .header("X-Auth-Roles", "REGISSEUR")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amountMad\":200.00,\"reason\":\"Dépassement\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("REFUND_EXCEEDS_PAID"));

        // 4. Remaining 150.00 refund → payment becomes REFUNDED
        mockMvc.perform(post("/api/v1/payments/" + p1Id + "/refund")
                        .header("Idempotency-Key", "idem-ref-2")
                        .header("X-Auth-Sub", "sub-reg")
                        .header("X-Auth-Roles", "REGISSEUR")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amountMad\":150.00,\"reason\":\"Solde remboursement\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/payments/" + p1Id)
                        .header("X-Auth-Sub", "sub-reg")
                        .header("X-Auth-Roles", "REGISSEUR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REFUNDED"));

        // 5. Daily reconciliation: collected 650.00, refunded 250.00, net 400.00
        String today = LocalDate.now(ZoneId.of("Africa/Casablanca")).toString();
        MvcResult recRes = mockMvc.perform(get("/api/v1/payments/reconciliation?date=" + today)
                        .header("X-Auth-Sub", "sub-reg")
                        .header("X-Auth-Roles", "REGISSEUR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentsCount").value(2))
                .andExpect(jsonPath("$.refundsCount").value(2))
                .andReturn();
        JsonNode rec = objectMapper.readTree(recRes.getResponse().getContentAsString());
        assertEquals(650.0, rec.get("totalCollectedMad").asDouble());
        assertEquals(250.0, rec.get("totalRefundedMad").asDouble());
        assertEquals(400.0, rec.get("netBalanceMad").asDouble());

        // 6. Outbox failure tracks error, then recovery sends once and replay does nothing
        assertEquals(0, outboxService.dispatchPending());
        List<PaymentOutboxEvent> afterFail = outboxRepository.findByStatusOrderByCreatedAtAsc(OutboxStatus.PENDING);
        assertEquals(2, afterFail.size());
        assertEquals(1, afterFail.get(0).getAttempts());
        assertNotNull(afterFail.get(0).getLastError());

        notifier.fail.set(false);
        assertEquals(2, outboxService.dispatchPending());
        assertEquals(2, notifier.sentCount.get());

        // Replay does nothing
        assertEquals(0, outboxService.dispatchPending());
        assertEquals(2, notifier.sentCount.get());
    }
}

