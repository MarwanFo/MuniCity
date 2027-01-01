package ma.municity.service;

import jakarta.ejb.DependsOn;
import jakarta.ejb.Schedule;
import jakarta.ejb.Singleton;
import jakarta.ejb.Startup;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

@Singleton
@Startup
@DependsOn("DatabaseMigration")
public class MinuteurRappels {
    static final ZoneId MAROC = ZoneId.of("Africa/Casablanca");

    @PersistenceContext(unitName = "municity")
    EntityManager em;
    Clock horloge = Clock.systemUTC();
    int heures = delai("MUNICITY_RAPPEL_RDV_HEURES", 24);
    int jours = delai("MUNICITY_RAPPEL_DELAI_JOURS", 2);

    private static int delai(String nom, int defaut) {
        String valeur = System.getenv(nom);
        int delai = valeur == null ? defaut : Integer.parseInt(valeur);
        if (delai < 1) {
            throw new IllegalArgumentException(nom + " doit être positif");
        }
        return delai;
    }

    @Schedule(hour = "*", minute = "*", second = "0", persistent = false)
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public void planifier() {
        Instant maintenant = horloge.instant();
        // Durée réelle pour le guichet, jours civils marocains pour les dossiers.
        var aujourdHui = maintenant.atZone(MAROC).toLocalDate();
        em.createNativeQuery("""
                WITH candidats AS (
                    SELECT gen_random_uuid() AS id, a.*, u.email
                    FROM rappel_actif a JOIN citoyen u ON u.id = a.citoyen_id
                    WHERE u.archive_le IS NULL
                      AND ((a.echeance IS NULL AND a.limite > ?1 AND a.limite <= ?2)
                           OR a.echeance BETWEEN CAST(?3 AS date) AND CAST(?5 AS date))
                      AND NOT EXISTS (SELECT 1 FROM evenement_sortant e WHERE e.cle_rappel = a.cle)
                )
                INSERT INTO evenement_sortant (id, type, cle_rappel, contenu_json)
                SELECT id, type, cle, jsonb_build_object(
                    'version', 1, 'type', type, 'eventId', id, 'correlationId', id,
                    'occurredAt', CAST(?4 AS text), 'citizenId', citoyen_id, 'recipientEmail', email)
                    || CASE WHEN echeance IS NULL
                        THEN jsonb_build_object('appointmentId', objet, 'annexId', annexe_id, 'startsAt', limite)
                        ELSE jsonb_build_object('applicationId', objet, 'dueDate', echeance)
                    END
                FROM candidats
                ORDER BY cle
                ON CONFLICT (cle_rappel) DO NOTHING
                """).setParameter(1, maintenant)
                .setParameter(2, maintenant.plus(heures, ChronoUnit.HOURS))
                .setParameter(3, aujourdHui.toString())
                .setParameter(4, maintenant.toString())
                .setParameter(5, aujourdHui.plusDays(jours).toString())
                .executeUpdate();
    }
}
