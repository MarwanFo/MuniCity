package ma.municity.service;

import jakarta.ejb.DependsOn;
import jakarta.ejb.EJB;
import jakarta.ejb.Schedule;
import jakarta.ejb.Singleton;
import jakarta.ejb.Startup;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;

@Singleton
@Startup
@DependsOn("DatabaseMigration")
public class AlertesCompletude {
    @PersistenceContext(unitName = "municity")
    EntityManager em;
    @EJB
    CanalInstructeur canal;

    @Schedule(hour = "*", minute = "*", second = "*/2", persistent = false)
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public void publier() {
        if (!canal.actif()) return;
        List<?> lignes = em.createNativeQuery("""
                SELECT id, instructeur_id, correlation_id FROM derogation_completude
                WHERE publiee_le IS NULL AND prochaine_tentative <= CURRENT_TIMESTAMP
                ORDER BY prochaine_tentative, id LIMIT 1 FOR UPDATE SKIP LOCKED
                """).getResultList();
        if (lignes.isEmpty()) return;
        var ligne = (Object[]) lignes.getFirst();
        boolean succes = canal.envoyer((UUID) ligne[0], (UUID) ligne[1], (String) ligne[2]);
        em.createNativeQuery(succes ? """
                UPDATE derogation_completude SET publiee_le=clock_timestamp(), tentatives=tentatives+1
                WHERE id=?1
                """ : """
                UPDATE derogation_completude
                SET prochaine_tentative=clock_timestamp()+interval '5 seconds' * LEAST(60, 1 << LEAST(tentatives,6)),
                    tentatives=tentatives+1 WHERE id=?1
                """).setParameter(1, ligne[0]).executeUpdate();
        if (!succes) Logger.getLogger(getClass().getName()).warning("Alerte JMS à réessayer " + ligne[0]);
    }
}
