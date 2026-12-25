package ma.municity.tax;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.municity.tax.model.TaxNotice;
import ma.municity.tax.service.TaxEventPublisher;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class RM04Test {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RecordingEventPublisher eventPublisher;

    @TestConfiguration
    static class TestPublisherConfig {
        @Bean
        @Primary
        RecordingEventPublisher recordingEventPublisher() {
            return new RecordingEventPublisher();
        }
    }

    static class RecordingEventPublisher implements TaxEventPublisher {
        final List<UUID> publishedEventIds = new CopyOnWriteArrayList<>();

        @Override
        public void publishTaxOverdueReminder(UUID eventId, TaxNotice notice, int monthsOverdue, String correlationId) {
            publishedEventIds.add(eventId);
        }
    }

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("CONSUL_ENABLED", () -> "false");
        registry.add("spring.datasource.url", () -> "jdbc:h2:mem:tax_rm04_db;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
    }

    @Test
    void rm04CoversDueDateRepeatedRemindersExact12MonthsOver12MonthsAndRegularization() throws Exception {
        // Create asset: 10000.00 MAD * 10.00% = 1000.00 MAD principal, due_date = 2025-06-30
        String assetRes = mockMvc.perform(post("/api/v1/taxes/assets")
                        .header("X-Auth-Sub", "sub-admin")
                        .header("X-Auth-Roles", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "citizenId": "cit-rm04",
                                  "householdId": "foy-rm04",
                                  "assetType": "COMMERCIAL_ACTIVITY",
                                  "label": "Boulangerie Atlas",
                                  "taxBaseMad": 10000.00,
                                  "ratePercent": 10.00
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String assetId = objectMapper.readTree(assetRes).get("id").asText();

        MvcResult issueRes = mockMvc.perform(post("/api/v1/taxes/notices/issue")
                        .header("X-Auth-Sub", "sub-admin")
                        .header("X-Auth-Roles", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fiscalYear\":2025,\"assetId\":\"" + assetId + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notices[0].dueDate").value("2025-06-30"))
                .andExpect(jsonPath("$.notices[0].totalAmountMad").value(1000.0))
                .andReturn();
        String noticeId = objectMapper.readTree(issueRes.getResponse().getContentAsString())
                .get("notices").get(0).get("id").asText();

        // 1. On due date (2025-06-30): 0 penalty, eligible = true
        mockMvc.perform(post("/api/v1/taxes/penalties/run?asOfDate=2025-06-30")
                        .header("X-Auth-Sub", "sub-admin")
                        .header("X-Auth-Roles", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updatedNoticesCount").value(0))
                .andExpect(jsonPath("$.remindersPublishedCount").value(0));

        // 2. 1 day after due date (2025-07-01, 0 completed months): 10% initial = 100.00 MAD, total = 1100.00 MAD
        mockMvc.perform(post("/api/v1/taxes/penalties/run?asOfDate=2025-07-01")
                        .header("X-Auth-Sub", "sub-admin")
                        .header("X-Auth-Roles", "ADMIN")
                        .header("X-Correlation-ID", "rm04-corr-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updatedNoticesCount").value(1))
                .andExpect(jsonPath("$.remindersPublishedCount").value(1))
                .andExpect(jsonPath("$.updatedNotices[0].status").value("OVERDUE"))
                .andExpect(jsonPath("$.updatedNotices[0].penaltyAmountMad").value(100.0))
                .andExpect(jsonPath("$.updatedNotices[0].totalAmountMad").value(1100.0));

        // 3. Repeated call on the same month (2025-07-15): 0 new reminders published
        mockMvc.perform(post("/api/v1/taxes/penalties/run?asOfDate=2025-07-15")
                        .header("X-Auth-Sub", "sub-admin")
                        .header("X-Auth-Roles", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.remindersPublishedCount").value(0));

        // 4. Exactly 12 months overdue (2026-06-30): 10% + 12*0.5% = 16% = 160.00 MAD, total = 1160.00 MAD, STILL ELIGIBLE
        mockMvc.perform(post("/api/v1/taxes/penalties/run?asOfDate=2026-06-30")
                        .header("X-Auth-Sub", "sub-admin")
                        .header("X-Auth-Roles", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.remindersPublishedCount").value(1))
                .andExpect(jsonPath("$.updatedNotices[0].penaltyAmountMad").value(160.0))
                .andExpect(jsonPath("$.updatedNotices[0].totalAmountMad").value(1160.0));

        mockMvc.perform(get("/api/v1/taxpayers/cit-rm04/eligibility?asOfDate=2026-06-30")
                        .header("X-Auth-Sub", "sub-core")
                        .header("X-Auth-Roles", "SERVICE_INTERNE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligible").value(true))
                .andExpect(jsonPath("$.reason").value("CLEAR"));

        // 5. Strictly > 12 months overdue (2026-07-01): BLOCKED (eligible = false, UNPAID_TAX_NOTICE)
        mockMvc.perform(get("/api/v1/taxpayers/cit-rm04/eligibility?asOfDate=2026-07-01")
                        .header("X-Auth-Sub", "sub-core")
                        .header("X-Auth-Roles", "SERVICE_INTERNE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligible").value(false))
                .andExpect(jsonPath("$.reason").value("UNPAID_TAX_NOTICE"));

        // 6. Regularization (markPaid) restores eligibility = true and updates history
        mockMvc.perform(post("/api/v1/taxes/notices/" + noticeId + "/pay")
                        .header("X-Auth-Sub", "sub-regisseur")
                        .header("X-Auth-Roles", "REGISSEUR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.totalAmountMad").value(1160.0));

        mockMvc.perform(get("/api/v1/taxpayers/cit-rm04/history?asOfDate=2026-07-01")
                        .header("X-Auth-Sub", "sub-cit-rm04")
                        .header("X-Auth-Citizen-Id", "cit-rm04")
                        .header("X-Auth-Roles", "CITOYEN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligibility.eligible").value(true))
                .andExpect(jsonPath("$.eligibility.reason").value("CLEAR"))
                .andExpect(jsonPath("$.notices[0].status").value("PAID"))
                .andExpect(jsonPath("$.reminders", hasSize(2)));

        assertEquals(2, eventPublisher.publishedEventIds.size());
    }
}

