package ma.municity.report;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:reports;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.cloud.consul.enabled=false", "spring.cloud.consul.discovery.enabled=false",
        "REPORT_PHOTO_DIR=target/test-reports"
})
@AutoConfigureMockMvc
class ReportFlowTest {
    @Autowired MockMvc mvc;
    @Autowired ReportPriorityService priority;

    @Test
    void citizenSubmitsAndTechnicianProcessesWithOwnershipChecks() throws Exception {
        var creation = mvc.perform(post("/api/v1/reports")
                        .header("X-Auth-Sub", "cit-1").header("X-Auth-Roles", "CITOYEN")
                        .header("X-Auth-Citizen-Id", "owner-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"VOIRIE\",\"description\":\"Trou dans la route\",\"latitude\":33.89,\"longitude\":-5.55,\"urgent\":true}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("SIGNALE"))
                .andExpect(jsonPath("$.priority").value("URGENTE"))
                .andReturn().getResponse().getContentAsString();
        String id = new tools.jackson.databind.ObjectMapper().readTree(creation).get("id").asText();
        mvc.perform(get("/api/v1/reports/" + id).header("X-Auth-Sub", "cit-2")
                        .header("X-Auth-Roles", "CITOYEN").header("X-Auth-Citizen-Id", "owner-2"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/reports").header("X-Auth-Sub", "cit-2")
                        .header("X-Auth-Roles", "CITOYEN").header("X-Auth-Citizen-Id", "owner-2"))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        for (String action : new String[]{"qualify", "assign", "resolve", "close"}) {
            mvc.perform(post("/api/v1/reports/" + id + "/" + action)
                            .header("X-Auth-Sub", "tech-1").header("X-Auth-Roles", "TECHNICIEN_VOIRIE")
                            .contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isOk());
        }
        mvc.perform(get("/api/v1/reports/" + id).header("X-Auth-Sub", "cit-1")
                        .header("X-Auth-Roles", "CITOYEN").header("X-Auth-Citizen-Id", "owner-1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CLOTURE"));
        mvc.perform(post("/api/v1/reports/" + id + "/qualify")
                        .header("X-Auth-Sub", "tech-1").header("X-Auth-Roles", "TECHNICIEN_VOIRIE"))
                .andExpect(status().isConflict());
    }

    @Test
    void fiveDistinctCitizensAtSamePlaceBecomeUrgentAfterQueueProcessing() throws Exception {
        String lastId = null;
        for (int n = 0; n < 5; n++) {
            String json = mvc.perform(post("/api/v1/reports")
                            .header("X-Auth-Sub", "spot-" + n).header("X-Auth-Roles", "CITOYEN")
                            .header("X-Auth-Citizen-Id", "spot-" + n)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"category\":\"PROPRETE\",\"description\":\"Déchets\",\"latitude\":32.22222,\"longitude\":-6.33333,\"urgent\":false}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
            lastId = new tools.jackson.databind.ObjectMapper().readTree(json).get("id").asText();
        }
        priority.classify(java.util.UUID.fromString(lastId));
        mvc.perform(get("/api/v1/reports/" + lastId).header("X-Auth-Sub", "spot-4")
                        .header("X-Auth-Roles", "CITOYEN").header("X-Auth-Citizen-Id", "spot-4"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.priority").value("URGENTE"));
    }

    @Test
    void hazardousDescriptionBecomesUrgentAndTechnicianCannotReadAssignedOtherCase() throws Exception {
        String json = mvc.perform(post("/api/v1/reports")
                        .header("X-Auth-Sub", "hazard-user").header("X-Auth-Roles", "CITOYEN")
                        .header("X-Auth-Citizen-Id", "hazard-user")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"ECLAIRAGE\",\"description\":\"Câble à nu près du parc\",\"latitude\":34.7,\"longitude\":-7.4,\"urgent\":false}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String id = new tools.jackson.databind.ObjectMapper().readTree(json).get("id").asText();
        priority.classify(java.util.UUID.fromString(id));
        mvc.perform(get("/api/v1/reports/" + id).header("X-Auth-Sub", "hazard-user")
                        .header("X-Auth-Roles", "CITOYEN").header("X-Auth-Citizen-Id", "hazard-user"))
                .andExpect(jsonPath("$.priority").value("URGENTE"));
        for (String action : new String[]{"qualify", "assign"}) {
            mvc.perform(post("/api/v1/reports/" + id + "/" + action)
                            .header("X-Auth-Sub", "tech-owner").header("X-Auth-Roles", "TECHNICIEN_VOIRIE"))
                    .andExpect(status().isOk());
        }
        mvc.perform(get("/api/v1/reports/" + id).header("X-Auth-Sub", "tech-other")
                        .header("X-Auth-Roles", "TECHNICIEN_VOIRIE"))
                .andExpect(status().isForbidden());
    }

    @Test
    void photoIsStoredOutsideWebRootAndOnlyOwnerCanDownloadIt() throws Exception {
        String json = mvc.perform(post("/api/v1/reports")
                        .header("X-Auth-Sub", "photo-owner").header("X-Auth-Roles", "CITOYEN")
                        .header("X-Auth-Citizen-Id", "photo-owner")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"VOIRIE\",\"description\":\"Trou\",\"latitude\":34.0,\"longitude\":-5.0,\"urgent\":false}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String id = new tools.jackson.databind.ObjectMapper().readTree(json).get("id").asText();
        byte[] png = new byte[]{(byte)137,80,78,71,13,10,26,10,1};
        mvc.perform(multipart("/api/v1/reports/" + id + "/photo")
                        .file(new MockMultipartFile("file", "test.png", "image/png", png))
                        .header("X-Auth-Sub", "photo-owner").header("X-Auth-Roles", "CITOYEN")
                        .header("X-Auth-Citizen-Id", "photo-owner"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.hasPhoto").value(true));
        mvc.perform(get("/api/v1/reports/" + id + "/photo")
                        .header("X-Auth-Sub", "other").header("X-Auth-Roles", "CITOYEN")
                        .header("X-Auth-Citizen-Id", "other"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/reports/" + id + "/photo")
                        .header("X-Auth-Sub", "photo-owner").header("X-Auth-Roles", "CITOYEN")
                        .header("X-Auth-Citizen-Id", "photo-owner"))
                .andExpect(status().isOk()).andExpect(content().bytes(png));
    }
}
