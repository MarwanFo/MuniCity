package ma.municity.tax;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class TaxServiceIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("CONSUL_ENABLED", () -> "false");
        registry.add("spring.datasource.url", () -> "jdbc:h2:mem:tax_b09_db;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
    }

    @Test
    void servesTaxApiDocumentation() throws Exception {
        mockMvc.perform(get("/api/v1/taxes/openapi"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/taxes/notices'].get").exists());
        mockMvc.perform(get("/api/v1/taxes/swagger-ui.html"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .contentTypeCompatibleWith(MediaType.TEXT_HTML));
    }

    @Test
    void annualEmissionIsUniquePerAssetAndYearAndOtherHouseholdCannotReadIt() throws Exception {
        // 1. Admin creates a commercial activity asset for cit-42 / foy-42
        String assetPayload = """
                {
                  "citizenId": "cit-42",
                  "householdId": "foy-42",
                  "assetType": "COMMERCIAL_ACTIVITY",
                  "label": "Café de la Place",
                  "taxBaseMad": 5000.00,
                  "ratePercent": 5.00
                }
                """;
        MvcResult assetRes = mockMvc.perform(post("/api/v1/taxes/assets")
                        .header("X-Auth-Sub", "sub-admin-1")
                        .header("X-Auth-Roles", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(assetPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.assetType").value("COMMERCIAL_ACTIVITY"))
                .andReturn();

        JsonNode assetJson = objectMapper.readTree(assetRes.getResponse().getContentAsString());
        String assetId = assetJson.get("id").asString();

        // 2. First annual emission for 2026 → 1 created (250.00 MAD)
        String issueBody = "{\"fiscalYear\":2026,\"assetId\":\"" + assetId + "\"}";
        MvcResult firstIssue = mockMvc.perform(post("/api/v1/taxes/notices/issue")
                        .header("X-Auth-Sub", "sub-admin-1")
                        .header("X-Auth-Roles", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(issueBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.createdCount").value(1))
                .andExpect(jsonPath("$.existingCount").value(0))
                .andExpect(jsonPath("$.notices[0].totalAmountMad").value(250.0))
                .andReturn();

        String noticeId = objectMapper.readTree(firstIssue.getResponse().getContentAsString())
                .get("notices").get(0).get("id").asString();

        // 3. Second emission for the SAME asset and year → 0 created, 1 existing (same notice ID)
        MvcResult secondIssue = mockMvc.perform(post("/api/v1/taxes/notices/issue")
                        .header("X-Auth-Sub", "sub-admin-1")
                        .header("X-Auth-Roles", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(issueBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.createdCount").value(0))
                .andExpect(jsonPath("$.existingCount").value(1))
                .andReturn();

        String secondNoticeId = objectMapper.readTree(secondIssue.getResponse().getContentAsString())
                .get("notices").get(0).get("id").asString();
        assertEquals(noticeId, secondNoticeId);

        // 4. Owner citizen (cit-42) can read their notice
        mockMvc.perform(get("/api/v1/taxes/notices/" + noticeId)
                        .header("X-Auth-Sub", "sub-cit-42")
                        .header("X-Auth-Citizen-Id", "cit-42")
                        .header("X-Auth-Roles", "CITOYEN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(noticeId));

        // 5. Another household (cit-99) CANNOT read cit-42's notice → 403 FORBIDDEN
        mockMvc.perform(get("/api/v1/taxes/notices/" + noticeId)
                        .header("X-Auth-Sub", "sub-cit-99")
                        .header("X-Auth-Citizen-Id", "cit-99")
                        .header("X-Auth-Roles", "CITOYEN"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("FORBIDDEN"));

        mockMvc.perform(get("/api/v1/taxes/notices")
                        .header("X-Auth-Sub", "sub-cit-99")
                        .header("X-Auth-Citizen-Id", "cit-99")
                        .header("X-Auth-Roles", "CITOYEN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // 6. Eligibility endpoint matches B02 contract
        mockMvc.perform(get("/api/v1/taxpayers/cit-42/eligibility")
                        .header("X-Auth-Sub", "sub-cit-42")
                        .header("X-Auth-Citizen-Id", "cit-42")
                        .header("X-Auth-Roles", "CITOYEN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligible").value(true))
                .andExpect(jsonPath("$.reason").value("CLEAR"));
    }

    @Test
    void openApiAndDesignSystemUiAreServed() throws Exception {
        mockMvc.perform(get("/api/v1/taxes/openapi"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/taxes/ui/index.html"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/taxes/ui/taxes.css"))
                .andExpect(status().isOk());
    }
}

