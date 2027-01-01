package ma.municity.report;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Path;
import java.sql.ResultSet;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ReportControllerTest {
    private final JdbcTemplate db = mock(JdbcTemplate.class);
    private final ReportController controller = new ReportController(db, Path.of("target", "test-reports").toString());

    private HttpServletRequest citizen(String id) {
        HttpServletRequest req = mock(HttpServletRequest.class);
        when(req.getHeader("X-Auth-Sub")).thenReturn("citizen-sub");
        when(req.getHeader("X-Auth-Roles")).thenReturn("CITOYEN");
        when(req.getHeader("X-Auth-Citizen-Id")).thenReturn(id);
        return req;
    }

    @Test
    void citizenCannotReadOtherCitizenReports() {
        HttpServletRequest req = citizen("citizen-1");
        when(db.query(anyString(), any(org.springframework.jdbc.core.RowMapper.class), eq("citizen-1")))
                .thenReturn(List.of());
        assertTrue(controller.list(req).isEmpty());
        verify(db).query(contains("WHERE citizen_id=?"), any(org.springframework.jdbc.core.RowMapper.class), eq("citizen-1"));
    }

    @Test
    void invalidRolesAndAnonymousCannotList() {
        HttpServletRequest req = mock(HttpServletRequest.class);
        assertEquals(401, assertThrows(ResponseStatusException.class, () -> controller.list(req)).getStatusCode().value());
        when(req.getHeader("X-Auth-Sub")).thenReturn("user");
        when(req.getHeader("X-Auth-Roles")).thenReturn("REGISSEUR");
        assertEquals(403, assertThrows(ResponseStatusException.class, () -> controller.list(req)).getStatusCode().value());
        verifyNoInteractions(db);
    }

    @Test
    void citizenCreatesReportWithServerOwnedIdentity() {
        UUID id = UUID.randomUUID();
        var req = citizen("citizen-1");
        when(db.query(anyString(), any(org.springframework.jdbc.core.RowMapper.class), any(UUID.class)))
                .thenReturn(List.of(new ReportController.Report(id, "citizen-1", ReportController.Category.VOIRIE,
                        "Trou dans la route", 33.8, -5.5, "URGENTE", ReportController.Status.SIGNALE,
                        null, false, OffsetDateTime.now())));
        var result = controller.create(new ReportController.NewReport(ReportController.Category.VOIRIE,
                "Trou dans la route", 33.8, -5.5, true), req);
        assertEquals(201, result.getStatusCode().value());
        verify(db).update(startsWith("INSERT INTO report("), any(UUID.class), eq("citizen-1"), eq("VOIRIE"),
                eq("Trou dans la route"), eq(33.8), eq(-5.5), eq("URGENTE"));
        verify(db).update(startsWith("INSERT INTO report_event"), any(UUID.class), eq("citizen-sub"), eq("SIGNALE"));
    }

    @Test
    void citizenCannotChangeStatus() {
        var req = citizen("citizen-1");
        assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> controller.qualify(UUID.randomUUID(), req)).getStatusCode().value());
        verifyNoInteractions(db);
    }

    @Test
    void technicianSeesQueueAndOwnCases() {
        var req = mock(HttpServletRequest.class);
        when(req.getHeader("X-Auth-Sub")).thenReturn("tech-1");
        when(req.getHeader("X-Auth-Roles")).thenReturn("TECHNICIEN_VOIRIE");
        controller.list(req);
        verify(db).query(contains("assigned_to=?"), any(org.springframework.jdbc.core.RowMapper.class), eq("tech-1"));
    }
}
