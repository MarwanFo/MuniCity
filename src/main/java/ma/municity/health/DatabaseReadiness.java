package ma.municity.health;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;
import org.eclipse.microprofile.health.HealthCheck;
import org.eclipse.microprofile.health.HealthCheckResponse;
import org.eclipse.microprofile.health.HealthCheckResponse.Status;
import org.eclipse.microprofile.health.Readiness;

import java.util.Optional;

@Readiness
@ApplicationScoped
public class DatabaseReadiness implements HealthCheck {

    @PersistenceContext(unitName = "municity")
    private EntityManager entityManager;

    @Override
    public HealthCheckResponse call() {
        Status status;
        try {
            // La table doit être accessible même avant le chargement des données.
            entityManager.createNativeQuery("SELECT 1 FROM annexe LIMIT 1").getResultList();
            status = Status.UP;
        } catch (PersistenceException ex) {
            status = Status.DOWN;
        }
        return new HealthCheckResponse("municity-db", status, Optional.empty());
    }
}
