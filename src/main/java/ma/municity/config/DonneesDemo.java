package ma.municity.config;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import jakarta.ejb.DependsOn;
import jakarta.ejb.Singleton;
import jakarta.ejb.Startup;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import javax.sql.DataSource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;

@Singleton
@Startup
@DependsOn("DatabaseMigration")
public class DonneesDemo {
    @Resource(lookup = "java:jboss/datasources/MuniCityDS")
    DataSource source;

    @PostConstruct
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    void initialiser() {
        charger(Boolean.parseBoolean(System.getenv("MUNICITY_DEMO")));
    }

    void charger(boolean demo) {
        if (!demo) return;
        try (var fichier = DonneesDemo.class.getResourceAsStream("/demo/jeu.sql");
             var connexion = source.getConnection();
             var statement = connexion.createStatement()) {
            statement.execute(new String(fichier.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException | SQLException e) {
            throw new IllegalStateException("Chargement du jeu de démonstration impossible", e);
        }
    }
}
