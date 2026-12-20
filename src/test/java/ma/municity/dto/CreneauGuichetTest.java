package ma.municity.dto;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CreneauGuichetTest {
    @Test
    void afficheLesHorairesDeCasablancaSansDecalageFixe() {
        assertEquals("10:00 – 10:30", horaire("2024-01-15T09:00:00Z"));
        assertEquals("09:00 – 09:30", horaire("2024-03-20T09:00:00Z"));
    }

    private String horaire(String utc) {
        Instant debut = Instant.parse(utc);
        return new CreneauGuichet(UUID.randomUUID(), "Centre", "Meknès", debut,
                debut.plusSeconds(1800), 1, 0, 0).getHoraire();
    }
}
