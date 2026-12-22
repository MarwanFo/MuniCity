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
        em.createNativeQuery("""
                insert into journal_audit(acteur_sub,action,type_entite,reference_entite,resultat,correlation_id)
                select 'SYSTEME','EXPIRATION_DELEGATION','delegation',cast(g.id as text),'EXPIREE',
                       cast(gen_random_uuid() as text)
                from delegation g where g.fin_exclusive<=clock_timestamp() and g.revoquee_le is null
                and not exists (select 1 from journal_audit j where j.action='EXPIRATION_DELEGATION'
                                and j.reference_entite=cast(g.id as text))
                on conflict do nothing
                """).executeUpdate();
    }
}
