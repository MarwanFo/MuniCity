package ma.municity.config;

import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DatabaseMigrationIT {

    @Test
    void restartingKeepsDataAndAppliesTheMigrationOnlyOnce() throws SQLException {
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
                        SELECT count(*) FROM flyway_schema_history WHERE version = '1' AND success
                        """)) {
                    assertTrue(result.next());
                    assertEquals(1, result.getInt(1));
                }
            }
        }
    }
}
