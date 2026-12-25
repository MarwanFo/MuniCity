package ma.municity.config;

import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DatabaseMigrationIT {

    @Test
    void restartingKeepsDataAndAppliesEachMigrationOnlyOnce() throws SQLException {
        try (var postgres = new PostgreSQLContainer("postgres:16-alpine")) {
            postgres.start();
            var source = new PGSimpleDataSource();
            source.setURL(postgres.getJdbcUrl());
            source.setUser(postgres.getUsername());
            source.setPassword(postgres.getPassword());

            var migration = new DatabaseMigration();
            migration.dataSource = source;
            migration.migrate();

            try (var connection = source.getConnection();
                 var statement = connection.createStatement()) {
                statement.executeUpdate("""
                        INSERT INTO annexe (id, code, nom, rue, ville, code_postal)
                        VALUES (gen_random_uuid(), 'A01', 'Centre', 'Rue du Parc', 'Meknès', '50000')
                        """);

                migration.migrate();

                try (var result = statement.executeQuery("SELECT nom FROM annexe WHERE code = 'A01'")) {
                    assertTrue(result.next());
                    assertEquals("Centre", result.getString("nom"));
                }
                try (var result = statement.executeQuery("""
                        SELECT version FROM flyway_schema_history
                        WHERE version IN ('1', '2', '3') AND success ORDER BY installed_rank
                        """)) {
                    assertTrue(result.next());
                    assertEquals("1", result.getString(1));
                    assertTrue(result.next());
                    assertEquals("2", result.getString(1));
                    assertTrue(result.next());
                    assertEquals("3", result.getString(1));
                    assertFalse(result.next());
                }
                try (var result = statement.executeQuery("SELECT 1 FROM citoyen WHERE sub_keycloak = 'test-a'")) {
                    assertFalse(result.next(), "Le jeu de test doit rester hors des migrations du cœur.");
                }
            }
        }
    }
}
