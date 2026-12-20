package ma.municity.dto;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;

public record CreneauGuichet(UUID id, String annexe, String ville, Instant debut, Instant fin,
                             int capacite, long occupes, long reservationsDuCitoyen) {
    private static final ZoneId ZONE = ZoneId.of("Africa/Casablanca");
    private static final DateTimeFormatter JOUR = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.FRENCH)
            .withZone(ZONE);
    private static final DateTimeFormatter HEURE = DateTimeFormatter.ofPattern("HH:mm").withZone(ZONE);

    // Accesseurs JavaBeans pour les versions de JSP EL qui ne lisent pas les records.
    public UUID getId() {
        return id;
    }

    public String getAnnexe() {
        return annexe;
    }

    public String getVille() {
        return ville;
    }

    public boolean isReserve() {
        return reservationsDuCitoyen > 0;
    }

    public String getJour() {
        return JOUR.format(debut);
    }

    public String getHoraire() {
        return HEURE.format(debut) + " – " + HEURE.format(fin);
    }

    public long getRestantes() {
        return capacite - occupes;
    }
}
