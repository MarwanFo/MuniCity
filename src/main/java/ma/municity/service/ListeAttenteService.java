package ma.municity.service;

import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Stateless
@TransactionAttribute(TransactionAttributeType.REQUIRED)
public class ListeAttenteService {
    // Un rendez-vous pris après le contrôle H−48 ne pouvait pas être confirmé à cette date.
    private static final String ECHEANCE = """
            COALESCE(r.offre_expire_le, CASE WHEN r.reserve_le > c.debut - interval '48 hours'
                THEN c.debut ELSE c.debut - interval '48 hours' END)
            """;
    @PersistenceContext(unitName = "municity")
    EntityManager em;
    Clock horloge = Clock.systemUTC();

    private Query sql(String texte, Object... valeurs) {
        Query requete = em.createNativeQuery(texte);
        for (int i = 0; i < valeurs.length; i++) {
            requete.setParameter(i + 1, valeurs[i]);
        }
        return requete;
    }

    // Le sujet provient de l'identité authentifiée, jamais du formulaire.
    public boolean inscrire(String sujet, UUID creneau) {
        if (sql("SELECT id FROM creneau WHERE id = ?1 FOR UPDATE", creneau).getResultList().isEmpty()) {
            return false;
        }
        return sql("""
                INSERT INTO liste_attente (annexe_id, citoyen_id)
                SELECT c.annexe_id, u.id FROM creneau c CROSS JOIN citoyen u
                WHERE c.id = ?1 AND u.sub_keycloak = ?2 AND c.debut > ?3
                  AND c.capacite = (SELECT count(*) FROM rendez_vous r
                                    WHERE r.creneau_id = c.id AND r.statut <> 'ANNULE')
                  AND NOT EXISTS (SELECT 1 FROM rendez_vous r WHERE r.creneau_id = c.id
                                  AND r.citoyen_id = u.id AND r.statut <> 'ANNULE')
                ON CONFLICT (annexe_id, citoyen_id) DO NOTHING
                """, creneau, sujet, horloge.instant()).executeUpdate() == 1;
    }

    public boolean confirmer(String sujet, UUID rendezVous) {
        var lignes = sql("""
                SELECT r.statut, r.offre_expire_le IS NOT NULL
                FROM rendez_vous r JOIN citoyen u ON u.id = r.citoyen_id
                WHERE r.id = ?1 AND u.sub_keycloak = ?2 FOR UPDATE OF r
                """, rendezVous, sujet).getResultList();
        if (lignes.isEmpty()) {
            return false;
        }
        Object[] ligne = (Object[]) lignes.getFirst();
        if ("CONFIRME".equals(ligne[0])) {
            return true;
        }
        Instant maintenant = horloge.instant();
        int modifie = sql("""
                UPDATE rendez_vous r SET statut = 'CONFIRME', version = r.version + 1
                FROM creneau c WHERE r.id = ?1 AND c.id = r.creneau_id AND r.statut = 'RESERVE'
                  AND ?2 < %s
                """.formatted(ECHEANCE), rendezVous, maintenant).executeUpdate();
        if (modifie == 1 && Boolean.TRUE.equals(ligne[1])) {
            notifier(rendezVous, "AppointmentBooked", maintenant);
        }
        return modifie == 1;
    }

    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public boolean traiterProchaine() {
        Instant maintenant = horloge.instant();
        var lignes = sql("""
                SELECT r.id, c.id, c.annexe_id, r.numero_place, r.citoyen_id,
                       r.offre_expire_le IS NULL, c.debut > ?1
                FROM rendez_vous r JOIN creneau c ON c.id = r.creneau_id
                WHERE r.statut = 'RESERVE'
                  AND %s <= ?1
                ORDER BY c.debut, c.id, r.numero_place
                LIMIT 1 FOR UPDATE OF c, r SKIP LOCKED
                """.formatted(ECHEANCE), maintenant).getResultList();
        if (lignes.isEmpty()) {
            return false;
        }
        Object[] place = (Object[]) lignes.getFirst();
        UUID initial = (UUID) place[0];
        sql("UPDATE rendez_vous SET statut = 'ANNULE', version = version + 1 WHERE id = ?1",
                initial).executeUpdate();
        if (Boolean.TRUE.equals(place[5])) {
            notifier(initial, "AppointmentCancelled", maintenant);
        }
        if (Boolean.TRUE.equals(place[6])) {
            proposer((UUID) place[1], (UUID) place[2], (int) place[3], (UUID) place[4], maintenant);
        }
        return true;
    }

    private void proposer(UUID creneau, UUID annexe, int numero, UUID precedent, Instant maintenant) {
        var candidats = sql("""
                SELECT a.citoyen_id FROM liste_attente a
                WHERE a.annexe_id = ?1 AND a.citoyen_id <> ?2
                  AND NOT EXISTS (SELECT 1 FROM rendez_vous r WHERE r.creneau_id = ?3
                                  AND r.citoyen_id = a.citoyen_id AND r.statut <> 'ANNULE')
                ORDER BY a.rang LIMIT 1 FOR UPDATE OF a
                """, annexe, precedent, creneau).getResultList();
        if (candidats.isEmpty()) {
            return;
        }
        UUID candidat = (UUID) candidats.getFirst();
        sql("DELETE FROM liste_attente WHERE annexe_id = ?1 AND citoyen_id = ?2",
                annexe, candidat).executeUpdate();
        UUID offre = UUID.randomUUID();
        sql("""
                INSERT INTO rendez_vous (id, citoyen_id, creneau_id, numero_place,
                                         capacite_creneau, statut, reserve_le, offre_expire_le)
                SELECT ?1, ?2, id, ?3, capacite, 'RESERVE', ?4, LEAST(debut, ?5)
                FROM creneau WHERE id = ?6
                """, offre, candidat, numero, maintenant, maintenant.plus(Duration.ofHours(12)), creneau)
                .executeUpdate();
        notifier(offre, "AppointmentOffered", maintenant);
    }

    private void notifier(UUID id, String type, Instant instant) {
        sql("""
                INSERT INTO evenement_sortant (id, type, contenu_json)
                SELECT ?1, CAST(?2 AS text), jsonb_build_object(
                    'eventId', CAST(?1 AS uuid), 'type', CAST(?2 AS text), 'version', 1,
                    'correlationId', CAST(?3 AS text), 'occurredAt', CAST(?4 AS text),
                    'appointmentId', r.id, 'annexId', c.annexe_id, 'startsAt', c.debut,
                    'citizenId', u.id, 'recipientEmail', u.email)
                    || CASE CAST(?2 AS text)
                        WHEN 'AppointmentOffered' THEN jsonb_build_object('expiresAt', r.offre_expire_le)
                        WHEN 'AppointmentCancelled' THEN jsonb_build_object('reasonCode', 'UNCONFIRMED')
                        ELSE CAST('{}' AS jsonb) END
                FROM rendez_vous r JOIN creneau c ON c.id = r.creneau_id
                JOIN citoyen u ON u.id = r.citoyen_id WHERE r.id = ?5
                """, UUID.randomUUID(), type, id.toString(), instant.toString(), id).executeUpdate();
    }
}
