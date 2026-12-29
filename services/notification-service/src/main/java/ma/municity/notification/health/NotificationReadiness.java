package ma.municity.notification.health;

import jakarta.annotation.Resource;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.health.HealthCheck;
import org.eclipse.microprofile.health.HealthCheckResponse;
import org.eclipse.microprofile.health.Readiness;

import javax.sql.DataSource;
import java.sql.Connection;

@Readiness
@ApplicationScoped
public class NotificationReadiness implements HealthCheck {

    @Resource(lookup = "java:jboss/datasources/NotificationDS")
    DataSource dataSource;

    @Override
    public HealthCheckResponse call() {
        try (Connection conn = dataSource.getConnection()) {
            boolean valid = conn.isValid(2);
            return valid
                    ? HealthCheckResponse.up("notification-db")
                    : HealthCheckResponse.down("notification-db");
        } catch (Exception ex) {
            return HealthCheckResponse.down("notification-db");
        }
    }
}

