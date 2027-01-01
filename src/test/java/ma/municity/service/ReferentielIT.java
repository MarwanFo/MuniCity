package ma.municity.service;

import ma.municity.dto.Administration.*;
import org.flywaydb.core.Flyway;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.*;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ReferentielIT {
    private final PostgreSQLContainer db = new PostgreSQLContainer("postgres:16-alpine");
    private SessionFactory sessions;

    @BeforeAll
    void demarrer() {
        db.start();
        Flyway.configure().dataSource(db.getJdbcUrl(), db.getUsername(), db.getPassword()).load().migrate();
        sessions = new Configuration()
                .setProperty("hibernate.connection.url", db.getJdbcUrl())
                .setProperty("hibernate.connection.username", db.getUsername())
                .setProperty("hibernate.connection.password", db.getPassword())
                .buildSessionFactory();
    }

    @AfterAll
    void arreter() {
        if (sessions != null) sessions.close();
        db.stop();
    }

    private void executer(Consumer<ReferentielService> operation) {
        sessions.inTransaction(em -> {
            var service = new ReferentielService();
            service.em = em;
            operation.accept(service);
        });
    }

    @Test
    void annexeConserveIdentiteEtRefuseModificationPerimee() {
        executer(r -> {
            r.enregistrerAnnexe(new Annexe(null, "nord", "Nord", "Rue A", "Meknès", "50000", true, 0));
            Annexe a = r.annexes().getFirst();
            assertEquals("NORD", a.code());
            r.enregistrerAnnexe(new Annexe(a.id(), a.code(), "Nord 2", "Rue B", "Meknès", "50001", true, 0));
            r.basculerAnnexe(a.id(), 1);
            Annexe archive = r.annexes().getFirst();
            assertFalse(archive.active());
            assertEquals("Rue B", archive.rue());
            assertEquals(a.id(), archive.id());
        });
        assertThrows(AdministrationRefusee.class, () -> executer(r -> r.basculerAnnexe(r.annexes().getFirst().id(), 0)));
        executer(r -> {
            r.basculerAnnexe(r.annexes().getFirst().id(), 2);
            assertTrue(r.annexes().getFirst().active());
        });
    }

    @Test
    void publicationConserveLesPiecesEtLesFraisDeChaqueVersion() {
        executer(r -> {
            r.enregistrerService(new Service(null, "URB", "Urbanisme", true, 0));
            UUID id = r.services().getFirst().id();
            r.enregistrerService(new Service(id, "URB", "Plans", true, 0));
            r.publier(null, 0, new Publication("PLAN", "Plan", id, 5, BigDecimal.TEN, "CIN\nActe", "Lettre"));
            Demarche v1 = r.demarches().getFirst();
            assertEquals("Acte\nCIN", v1.obligatoires());
            assertEquals("Lettre", v1.facultatives());
            assertEquals("Plans", v1.nomService());
            r.publier(v1.id(), 0, new Publication("PLAN", "Plan 2", id, 2, BigDecimal.ZERO, "Lettre", ""));
            Demarche v2 = r.demarches().getFirst();
            assertEquals(1, r.demarches().size());
            assertEquals(2, v2.revision());
            assertTrue(v2.active());
            assertEquals("Lettre", v2.obligatoires());
            assertEquals("", v2.facultatives());
            r.archiverDemarche(v2.id(), 0);
            assertFalse(r.demarches().getFirst().active());
            assertEquals(3L, r.em.createNativeQuery("select count(*) from type_piece").getSingleResult());
            assertEquals(3L, r.em.createNativeQuery("""
                    select count(*) from demarche d join exigence_piece e on d.id=e.demarche_id
                    where d.revision=1 and d.frais_mad=10 and not d.active
                    """).getSingleResult());
            r.basculerService(id, 1);
            assertFalse(r.services().getFirst().actif());
        });
        assertThrows(AdministrationRefusee.class, () -> executer(r -> r.publier(null, 0,
                new Publication("PLAN2", "Plan", r.services().getFirst().id(), 1, BigDecimal.ZERO, "", ""))));
        assertThrows(AdministrationRefusee.class, () -> executer(r ->
                r.enregistrerService(new Service(null, "URB", "Autre", true, 0))));
    }

    @Test
    void validationAvantEcriture() {
        var r = new ReferentielService();
        for (String code : new String[]{"", "A B", "X".repeat(33), "-test"}) {
            assertThrows(AdministrationRefusee.class, () -> r.enregistrerService(new Service(null, code, "Nom", true, 0)));
        }
        for (String frais : new String[]{"-1", "1.001", "10000000000"}) {
            assertThrows(AdministrationRefusee.class, () -> r.publier(null, 0,
                    new Publication("A", "Acte", UUID.randomUUID(), 1, new BigDecimal(frais), "", "")));
        }
        assertThrows(AdministrationRefusee.class, () -> r.publier(null, 0,
                new Publication("A", "Acte", UUID.randomUUID(), 1, BigDecimal.ZERO, "CIN", " cin ")));
    }
}
