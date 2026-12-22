package ma.municity.service;

import jakarta.ejb.DependsOn;
import jakarta.ejb.EJB;
import jakarta.ejb.Schedule;
import jakarta.ejb.Singleton;
import jakarta.ejb.Startup;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.json.Json;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

@Singleton
@Startup
@DependsOn("DatabaseMigration")
public class RelaisEvenements {

    private static final Logger LOG = Logger.getLogger(RelaisEvenements.class.getName());

    @PersistenceContext(unitName = "municity")
    EntityManager em;

    @EJB
    PublicationJms publication;

    @Schedule(hour = "*", minute = "*", second = "*", persistent = false)
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public void publier() {
        if (!publication.active()) {
            return;
        }
        // Une transaction par message. Un autre nœud peut traiter les lignes non verrouillées.
        List<?> lignes = em.createNativeQuery("""
                SELECT id, CAST(contenu_json AS text), contenu_json ->> 'correlationId'
                FROM evenement_sortant
                WHERE publie_le IS NULL AND prochaine_tentative <= now()
                ORDER BY prochaine_tentative, cree_le, id
                LIMIT 1 FOR UPDATE SKIP LOCKED
                """).getResultList();
        if (lignes.isEmpty()) {
            return;
        }
        Object[] evenement = (Object[]) lignes.getFirst();
        String correlation = (String) evenement[2];
        boolean envoye = publication.envoyer((String) evenement[1], correlation);
        em.createNativeQuery(envoye ? """
                UPDATE evenement_sortant SET publie_le = clock_timestamp(), tentatives = tentatives + 1
                WHERE id = ?1
                """ : """
                UPDATE evenement_sortant
                SET prochaine_tentative = clock_timestamp() + interval '5 seconds' * LEAST(60, 1 << LEAST(tentatives, 6)),
                    tentatives = tentatives + 1
                WHERE id = ?1
                """)
                .setParameter(1, evenement[0])
                .executeUpdate();
        LOG.log(envoye ? Level.INFO : Level.WARNING, () -> Json.createObjectBuilder()
                .add("eventId", evenement[0].toString())
                .add("correlationId", correlation)
                .add("publication", envoye ? "envoyee" : "a_reessayer")
                .build().toString());
    }
}
