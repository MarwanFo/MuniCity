package ma.municity.service;

import jakarta.ejb.DependsOn;
import jakarta.ejb.EJB;
import jakarta.ejb.Schedule;
import jakarta.ejb.Singleton;
import jakarta.ejb.Startup;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;

@Singleton
@Startup
@DependsOn("DatabaseMigration")
public class MinuteurAttente {
    @EJB
    ListeAttenteService service;

    @Schedule(hour = "*", minute = "*", second = "0", persistent = false)
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public void verifier() {
        // Une transaction indépendante par place. Le prochain passage reprend le reliquat.
        for (int i = 0; i < 100; i++) {
            if (!service.traiterProchaine()) {
                break;
            }
        }
    }
}
