package ma.municity.service;

import ma.municity.model.*;
import org.flywaydb.core.Flyway;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class RevueTechniqueIT {
    @Test
    void verifierModeleEtCache() throws Exception {
        try (var db = new PostgreSQLContainer("postgres:16-alpine")) {
            db.start();
            Flyway.configure().dataSource(db.getJdbcUrl(), db.getUsername(), db.getPassword()).load().migrate();
            var config = new Configuration()
                    .setProperty("hibernate.connection.url", db.getJdbcUrl())
                    .setProperty("hibernate.connection.username", db.getUsername())
                    .setProperty("hibernate.connection.password", db.getPassword())
                    .setProperty("hibernate.hbm2ddl.auto", "validate");
            List.of(Annexe.class, Citoyen.class, Foyer.class, Creneau.class, RendezVous.class,
                    ServiceMunicipal.class, Demarche.class, TypePiece.class, Agent.class,
                    Demande.class, PieceJustificative.class, Intervention.class, Delegation.class,
                    Affectation.class, DerogationCompletude.class, EvenementSortant.class)
                    .forEach(config::addAnnotatedClass);
            try (var factory = config.buildSessionFactory(); var em = factory.openSession()) {
                assertTrue(factory.getMetamodel().getEntities().size() >= 15);
                var cache = new CacheMunicipal();
                cache.catalogue = new CatalogueService();
                cache.catalogue.em = em;
                cache.em = em;
                cache.charger();
                assertTrue(cache.demarches().isEmpty());
                var demo = new ma.municity.config.DemoTestSupport();
                demo.chargerDeuxFois(db);
                var minuterie = new Actualisation();
                minuterie.cache = cache;
                minuterie.chaqueMinute();
                assertEquals(20, cache.demarches().size());
                assertEquals(150L, cache.tableau().demandesParStatut().get("DEPOSEE"));
                assertEquals(3L, em.createQuery("select count(a) from Annexe a", Long.class).getSingleResult());
                assertEquals(300L, em.createQuery("select count(c) from Citoyen c", Long.class).getSingleResult());
                em.beginTransaction();
                em.persist(new Demande("TEST-18",
                        em.createQuery("from Citoyen", Citoyen.class).setMaxResults(1).getSingleResult(),
                        em.createQuery("from Annexe", Annexe.class).setMaxResults(1).getSingleResult(),
                        em.createQuery("from Demarche", Demarche.class).setMaxResults(1).getSingleResult()));
                em.flush();
                assertNotNull(em.createQuery("select d.creeLe from Demande d where d.numero='TEST-18'",
                        java.time.Instant.class).getSingleResult());
                em.createNativeMutationQuery("""
                    insert into type_piece(code,libelle) values ('TEST','Justificatif')
                    """).executeUpdate();
                em.createNativeMutationQuery("""
                    insert into exigence_piece select d.id,t.id,true from demarche d cross join type_piece t
                    """).executeUpdate();
                assertEquals(20L, em.createQuery("select count(d) from TypePiece t join t.demarches d",
                        Long.class).getSingleResult());
                assertEquals(151L, em.createQuery("select count(d) from Demande d left join d.pieces p",
                        Long.class).getSingleResult());
                em.getTransaction().rollback();
            }
        }
    }
}
