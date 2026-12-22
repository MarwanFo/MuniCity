package ma.municity.service;

import jakarta.json.Json;
import jakarta.persistence.EntityManager;
import ma.municity.model.Citoyen;
import ma.municity.model.Creneau;

import java.time.Instant;
import java.util.UUID;

final class EvenementReservation {

    private static final String TYPE = "AppointmentBooked";

    private EvenementReservation() {
    }

    static void enregistrer(EntityManager em, UUID reservation, Citoyen citoyen, Creneau creneau,
                            Instant instant, String correlation) {
        UUID id = UUID.randomUUID();
        var contenu = Json.createObjectBuilder()
                .add("version", 1)
                .add("type", TYPE)
                .add("eventId", id.toString())
                .add("occurredAt", instant.toString())
                .add("correlationId", correlation)
                .add("appointmentId", reservation.toString())
                .add("citizenId", citoyen.getId().toString())
                .add("recipientEmail", citoyen.getEmail())
                .add("annexId", creneau.getAnnexe().getId().toString())
                .add("startsAt", creneau.getDebut().toString())
                .build();

        em.createNativeQuery("""
                INSERT INTO evenement_sortant (id, type, contenu_json)
                VALUES (?1, ?2, CAST(?3 AS jsonb))
                """)
                .setParameter(1, id)
                .setParameter(2, TYPE)
                .setParameter(3, contenu.toString())
                .executeUpdate();
    }
}
