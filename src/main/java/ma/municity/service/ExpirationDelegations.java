package ma.municity.service;

import jakarta.ejb.DependsOn;
import jakarta.ejb.Schedule;
import jakarta.ejb.Singleton;
import jakarta.ejb.Startup;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

@Singleton
@Startup
@DependsOn("DatabaseMigration")
public class ExpirationDelegations {
    @PersistenceContext(unitName="municity")
    EntityManager em;

    @Schedule(hour="*", minute="*", persistent=false)
    public void tracer() {
        em.createNativeQuery("select noter_expirations()").getSingleResult();
    }
}
