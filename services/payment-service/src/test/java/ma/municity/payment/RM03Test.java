package ma.municity.payment;

import tools.jackson.databind.ObjectMapper;
import ma.municity.payment.dto.CalculateExemptionRequest;
import ma.municity.payment.dto.FeeAssessmentDto;
import ma.municity.payment.model.FeeAssessment.AssessmentStatus;
import ma.municity.payment.model.HouseholdExemptionQuota;
import ma.municity.payment.model.HouseholdQuotaId;
import ma.municity.payment.repository.HouseholdExemptionQuotaRepository;
import ma.municity.payment.service.ExemptionCalculationService;
import ma.municity.payment.soap.HouseholdSituation;
import ma.municity.payment.soap.NationalRegistrySoapClient;
import ma.municity.payment.soap.RegistryUnavailableException;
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

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class RM03Test {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ExemptionCalculationService calculationService;

    @Autowired
    private HouseholdExemptionQuotaRepository quotaRepository;

    @Autowired
    private ToggleableSoapClient soapClient;

    @Autowired
    private ObjectMapper objectMapper;

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("CONSUL_ENABLED", () -> "false");
        registry.add("spring.datasource.url", () -> "jdbc:h2:mem:payment_rm03_db;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("municity.exemption.annual-household-cap-mad", () -> "1000.00");
        registry.add("municity.exemption.recalculate-fixed-delay-ms", () -> "600000");
    }

    @TestConfiguration
    static class SoapStubConfig {
        @Bean
        @Primary
        ToggleableSoapClient toggleableSoapClient() {
            return new ToggleableSoapClient();
        }
    }

    static class ToggleableSoapClient extends NationalRegistrySoapClient {
        final AtomicBoolean available = new AtomicBoolean(true);

        ToggleableSoapClient() {
            super("http://127.0.0.1:0/ws/registry?wsdl", 500, 500);
        }

        @Override
        public HouseholdSituation fetchHouseholdSituation(String householdId) {
            if (!available.get()) {
                throw new RegistryUnavailableException("Simulated SOAP outage", new RuntimeException("down"));
            }
            HouseholdSituation s = new HouseholdSituation();
            s.setFound(true);
            s.setHouseholdId(householdId);
            s.setCategory("SOCIAL_AID");
            s.setAnnualIncomeMad(new BigDecimal("18000.00"));
            s.setDependentsCount(3);
            s.setExemptionEligible(true);
            return s;
        }
    }

    @Test
    void rm03EnforcesAnnualCeilingYearResetOutageRecoveryAndNoDoubleExemption() throws Exception {
        soapClient.available.set(true);

        // 1. First request in 2026: base 1200.00 * 50% = 600.00 exemption (400.00 remaining)
        mockMvc.perform(post("/api/v1/payments/exemptions/calculate").header("X-Auth-Roles", "SERVICE_INTERNE")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "referenceId": "rm03-2026-1",
                                  "citizenId": "cit-42",
                                  "householdId": "foy-42",
                                  "fiscalYear": 2026,
                                  "baseAmountMad": 1200.00
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CALCULATED"))
                .andExpect(jsonPath("$.exemptionAppliedMad").value(600.0))
                .andExpect(jsonPath("$.netAmountMad").value(600.0));

        mockMvc.perform(get("/api/v1/payments/exemptions/rm03-2026-1")
                        .header("X-Auth-Roles", "CITOYEN")
                        .header("X-Auth-Citizen-Id", "cit-43"))
                .andExpect(status().isForbidden());

        // 2. Second request in 2026: raw 600.00 capped to remaining 400.00
        mockMvc.perform(post("/api/v1/payments/exemptions/calculate").header("X-Auth-Roles", "SERVICE_INTERNE")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "referenceId": "rm03-2026-2",
                                  "citizenId": "cit-42",
                                  "householdId": "foy-42",
                                  "fiscalYear": 2026,
                                  "baseAmountMad": 1200.00
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exemptionAppliedMad").value(400.0))
                .andExpect(jsonPath("$.netAmountMad").value(800.0));

        // 3. Year change (2027) resets annual cap to 1000.00 MAD
        mockMvc.perform(post("/api/v1/payments/exemptions/calculate").header("X-Auth-Roles", "SERVICE_INTERNE")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "referenceId": "rm03-2027-1",
                                  "citizenId": "cit-42",
                                  "householdId": "foy-42",
                                  "fiscalYear": 2027,
                                  "baseAmountMad": 1200.00
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exemptionAppliedMad").value(600.0));

        // 4. SOAP outage → 202 Accepted + EN_ATTENTE_REGISTRE_NATIONAL
        soapClient.available.set(false);
        mockMvc.perform(post("/api/v1/payments/exemptions/calculate").header("X-Auth-Roles", "SERVICE_INTERNE")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "referenceId": "rm03-2027-outage",
                                  "citizenId": "cit-42",
                                  "householdId": "foy-42",
                                  "fiscalYear": 2027,
                                  "baseAmountMad": 400.00
                                }
                                """))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("EN_ATTENTE_REGISTRE_NATIONAL"))
                .andExpect(jsonPath("$.exemptionAppliedMad").value(0.0))
                .andExpect(jsonPath("$.netAmountMad").value(400.0));

        // 5. SOAP recovers → scheduled recalculation resolves once (200.00 exemption), second run resolves 0
        soapClient.available.set(true);
        assertEquals(1, calculationService.recalculatePending());
        assertEquals(0, calculationService.recalculatePending());

        FeeAssessmentDto resolved = calculationService.findByReference("rm03-2027-outage").orElseThrow();
        assertEquals(AssessmentStatus.CALCULATED, resolved.status());
        assertEquals(0, new BigDecimal("200.00").compareTo(resolved.exemptionAppliedMad()));
        assertEquals(0, new BigDecimal("200.00").compareTo(resolved.netAmountMad()));

        // Replaying calculateOrDefer on already-calculated reference does NOT double-exempt
        FeeAssessmentDto replay = calculationService.calculateOrDefer(new CalculateExemptionRequest(
                "rm03-2027-outage", "cit-42", "foy-42", 2027, new BigDecimal("400.00")));
        assertEquals(0, new BigDecimal("200.00").compareTo(replay.exemptionAppliedMad()));

        HouseholdExemptionQuota quota2027 = quotaRepository.findById(new HouseholdQuotaId("foy-42", 2027)).orElseThrow();
        assertEquals(0, new BigDecimal("800.00").compareTo(quota2027.getUsedExemptionMad()));
    }

    @Test
    void concurrentCalculationsNeverExceedHouseholdAnnualCeiling() throws Exception {
        soapClient.available.set(true);
        int threads = 6;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Callable<FeeAssessmentDto>> tasks = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            final int idx = i;
            tasks.add(() -> calculationService.calculateOrDefer(new CalculateExemptionRequest(
                    "rm03-conc-" + idx, "cit-conc", "foy-conc", 2026, new BigDecimal("1000.00"))));
        }

        List<Future<FeeAssessmentDto>> futures = pool.invokeAll(tasks);
        pool.shutdown();

        BigDecimal totalApplied = BigDecimal.ZERO;
        for (Future<FeeAssessmentDto> f : futures) {
            totalApplied = totalApplied.add(f.get().exemptionAppliedMad());
        }
        assertEquals(0, new BigDecimal("1000.00").compareTo(totalApplied));

        HouseholdExemptionQuota quota = quotaRepository.findById(new HouseholdQuotaId("foy-conc", 2026)).orElseThrow();
        assertEquals(0, new BigDecimal("1000.00").compareTo(quota.getUsedExemptionMad()));
    }
}

