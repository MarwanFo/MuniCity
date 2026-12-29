package ma.municity.config;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import jakarta.ejb.Singleton;
import jakarta.ejb.Startup;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import org.flywaydb.core.Flyway;

import javax.sql.DataSource;

@Singleton
@Startup
public class DatabaseMigration {

    @Resource(lookup = "java:jboss/datasources/MuniCityDS")
    DataSource dataSource;

    // Flyway gère lui-même la transaction et le verrou de migration.
    @PostConstruct
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    void migrate() {
        var flyway = Flyway.configure()
                .dataSource(dataSource)
                .load();
        if (Boolean.parseBoolean(System.getenv("MUNICITY_MIGRATIONS_EXTERNES"))) {
            flyway.validate();
        } else {
            flyway.migrate();
        }
    }
}
