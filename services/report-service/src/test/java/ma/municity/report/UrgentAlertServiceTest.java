package ma.municity.report;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class UrgentAlertServiceTest {
    @Test
    void urgentAlertGoesToManagerAndOnCallTechnician() {
        JdbcTemplate db = mock(JdbcTemplate.class);
        JavaMailSender mail = mock(JavaMailSender.class);
        UUID id = UUID.randomUUID();
        when(db.queryForList(anyString(), eq(UUID.class))).thenReturn(List.of(id));
        when(db.queryForMap(anyString(), eq(id))).thenReturn(Map.of("category", "VOIRIE", "latitude", 34.0, "longitude", -5.0));
        new UrgentAlertService(db, mail, "manager@example.invalid", "oncall@example.invalid").sendPending();
        var sent = org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail).send(sent.capture());
        assertArrayEquals(new String[]{"manager@example.invalid", "oncall@example.invalid"}, sent.getValue().getTo());
        verify(db).update(contains("SET sent_at"), eq(id));
    }
}
