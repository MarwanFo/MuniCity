package ma.municity.service;

import ma.municity.model.Demarche;
import ma.municity.model.ServiceMunicipal;
import ma.municity.model.TypePiece;
import org.flywaydb.core.Flyway;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CatalogueIT {
    private final PostgreSQLContainer db = new PostgreSQLContainer("postgres:16-alpine");
    private SessionFactory sessions;

    @BeforeAll
    void demarrer() {
        db.start();
        var flyway = Flyway.configure().dataSource(db.getJdbcUrl(), db.getUsername(), db.getPassword())
                .locations("classpath:db/migration", "classpath:catalogue").load();
        flyway.migrate();
        assertEquals(0, flyway.migrate().migrationsExecuted);
        sessions = new Configuration()
                .addAnnotatedClass(ServiceMunicipal.class)
                .addAnnotatedClass(Demarche.class)
                .addAnnotatedClass(TypePiece.class)
                .setProperty("hibernate.connection.url", db.getJdbcUrl())
                .setProperty("hibernate.connection.username", db.getUsername())
                .setProperty("hibernate.connection.password", db.getPassword())
                .setProperty("hibernate.hbm2ddl.auto", "validate")
                .buildSessionFactory();
    }

    @AfterAll
    void arreter() {
        if (sessions != null) {
            sessions.close();
        }
        db.stop();
    }

    private <T> T consulter(Function<CatalogueService, T> lecture) {
        return sessions.fromTransaction(em -> {
            var service = new CatalogueService();
            service.em = em;
            return lecture.apply(service);
        });
    }

    @Test
    void listeEtFichesRestituentLeReferentielPublie() {
        var fiches = consulter(CatalogueService::lister);
        assertEquals(5, fiches.size());
        for (var fiche : fiches) {
            assertEquals(Optional.of(fiche), consulter(s -> s.consulter(fiche.code())));
        }
        var travaux = consulter(s -> s.consulter("TRAVAUX")).orElseThrow();
        assertEquals("Urbanisme", travaux.getService());
        assertEquals("Autorisation de travaux", travaux.getLibelle());
        assertEquals(15, travaux.getDelaiJours());
        assertEquals(new BigDecimal("150.50"), travaux.getFraisMad());
        assertFalse(travaux.isGratuite());
        assertEquals(List.of("Note descriptive du projet", "Plan de situation"), travaux.getObligatoires());
        assertEquals(List.of("Photographie du site"), travaux.getFacultatives());
        assertThrows(UnsupportedOperationException.class, () -> travaux.obligatoires().clear());
        var plan = consulter(s -> s.consulter("PLAN")).orElseThrow();
        assertEquals(0, plan.delaiJours());
        assertTrue(plan.obligatoires().isEmpty() && plan.facultatives().isEmpty());
    }

    @Test
    void seuleLaRevisionActiveEstVisibleMemeEnAccesDirect() {
        var naissance = consulter(s -> s.consulter("NAISSANCE")).orElseThrow();
        assertEquals(1, naissance.delaiJours());
        assertEquals(new BigDecimal("0.00"), naissance.fraisMad());
        assertTrue(naissance.isGratuite());
        assertEquals(List.of("Copie de la carte nationale d’identité"), naissance.obligatoires());
        for (String code : List.of("", "BROUILLON", "RETRAIT", "INCONNU", "' OR 1=1 --")) {
            assertTrue(consulter(s -> s.consulter(code)).isEmpty());
        }
    }

    @Test
    void uneSeuleRevisionPublieeParCode() throws SQLException {
        try (var connexion = db.createConnection(""); var sql = connexion.createStatement()) {
            var erreur = assertThrows(SQLException.class, () -> sql.executeUpdate(
                    "UPDATE demarche SET active = true WHERE code = 'NAISSANCE' AND revision = 1"));
            assertEquals("23505", erreur.getSQLState());
        }
    }

    @Test
    void modificationDuReferentielVisibleSansRedemarrage() {
        try (var em = sessions.openSession()) {
            var tx = em.beginTransaction();
            em.createNativeMutationQuery("UPDATE demarche SET frais_mad = 9.75 WHERE code = 'TRAVAUX'").executeUpdate();
            var service = new CatalogueService();
            service.em = em;
            assertEquals(new BigDecimal("9.75"), service.consulter("TRAVAUX").orElseThrow().fraisMad());
            em.createNativeMutationQuery("UPDATE service SET actif = false").executeUpdate();
            assertTrue(service.lister().isEmpty());
            assertTrue(service.consulter("TRAVAUX").isEmpty());
            tx.rollback();
        }
    }
}
