package ma.municity.service;

import jakarta.ejb.DependsOn;
import jakarta.ejb.Schedule;
import jakarta.ejb.Singleton;
import jakarta.ejb.Startup;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

@Singleton
@Startup
@DependsOn("DatabaseMigration")
public class MinuteurDelais {
    @PersistenceContext(unitName = "municity")
    EntityManager em;

    // Rattraper les dépôts incomplets sans écraser une échéance fixée ou reportée.
    @Schedule(hour = "*", minute = "*/15", second = "0", persistent = false)
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public void completer() {
        em.createNativeQuery("""
                UPDATE demande d SET echeance = v.date_limite, version = d.version + 1
                FROM delai_dossier v WHERE v.id = d.id AND d.echeance IS NULL
                  AND d.depose_le IS NOT NULL
                """).executeUpdate();
    }
}
