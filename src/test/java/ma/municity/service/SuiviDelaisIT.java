package ma.municity.service;

import jakarta.ejb.SessionContext;
import org.flywaydb.core.Flyway;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.*;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SuiviDelaisIT {
    private final PostgreSQLContainer db = new PostgreSQLContainer("postgres:16-alpine");
    private SessionFactory sessions;
    private static final String CHEF = "RESPONSABLE_SERVICE";

    @BeforeAll
    void demarrer() {
        db.start();
        Flyway.configure().dataSource(db.getJdbcUrl(), db.getUsername(), db.getPassword())
                .locations("classpath:db/migration", "classpath:acces", "classpath:delais").load().migrate();
        sessions = new Configuration().setProperty("hibernate.connection.url", db.getJdbcUrl())
                .setProperty("hibernate.connection.username", db.getUsername())
                .setProperty("hibernate.connection.password", db.getPassword()).buildSessionFactory();
    }

    @AfterAll
    void fermer() {
        if (sessions != null) sessions.close();
        db.stop();
    }

    private void verifier(Consumer<Session> test) {
        try (var session = sessions.openSession()) {
            var tx = session.beginTransaction();
            try {
                test.accept(session);
            } finally {
                tx.rollback();
            }
        }
    }

    private SuiviDelais agent(Session s, int sujet, String role, int jour) {
        var service = new SuiviDelais();
        service.em = s;
        service.contexte = mock(SessionContext.class);
        when(service.contexte.getCallerPrincipal()).thenReturn(() -> "20000000-0000-0000-0000-00000000000" + sujet);
        when(service.contexte.isCallerInRole(role)).thenReturn(true);
        var minuit = LocalDate.of(2025,10,jour).atStartOfDay(ZoneId.of("Africa/Casablanca"));
        service.horloge = Clock.fixed(minuit.toInstant(), ZoneOffset.UTC);
        return service;
    }

    @Test
    void deuxDemarchesAvantLeJourEtApres() {
        verifier(s -> {
            for (String code : new String[]{"ACTE","PERMIS"}) {
                int limite = code.equals("ACTE") ? 3 : 7;
                for (int delta = -1; delta <= 1; delta++) {
                    var tableau = agent(s, 6, CHEF, limite + delta).consulter(code, false);
                    assertEquals(1, tableau.lignes().size());
                    var ligne = tableau.lignes().getFirst();
                    assertEquals(LocalDate.of(2025,10,2), ligne.depot());
                    assertEquals(LocalDate.of(2025,10,limite), ligne.limite());
                    assertEquals(delta, ligne.ecart());
                    assertEquals(delta == 0 ? 1 : 0, tableau.urgents());
                    assertEquals(delta > 0 ? 1 : 0, tableau.retards());
                }
            }
        });
    }

    @Test
    void memeJourCivilPourDepotEtConsultationPresDeMinuit() {
        verifier(s -> {
            s.createNativeMutationQuery("update demande set depose_le='2030-10-01 23:30:00Z'").executeUpdate();
            var chef = agent(s, 6, CHEF, 1);
            chef.horloge = Clock.fixed(java.time.Instant.parse("2030-10-01T23:30:00Z"), ZoneOffset.UTC);
            var t = chef.consulter("ACTE", false);
            assertEquals(t.jour(), t.lignes().getFirst().depot());
            assertEquals(-1, t.lignes().getFirst().ecart());
        });
    }

    @Test
    void retardEtTriSansDossiersCloturesOuSansDepot() {
        verifier(s -> {
            var chef = agent(s, 6, CHEF, 5);
            var tous = chef.consulter("", false);
            assertEquals(2, tous.lignes().size());
            assertEquals("MC-1001", tous.lignes().getFirst().numero());
            assertEquals(1, chef.consulter("", true).lignes().size());
            assertEquals(2, chef.consulter("", true).lignes().getFirst().ecart());
            s.createNativeMutationQuery("update demande set statut='ACCEPTEE' where numero='MC-1001'").executeUpdate();
            s.createNativeMutationQuery("update demande set depose_le=null where numero='MC-1002'").executeUpdate();
            assertTrue(chef.consulter("", false).lignes().isEmpty());
        });
    }

    @Test
    void minuterieIdempotenteEtReportConserve() {
        verifier(s -> {
            s.createNativeMutationQuery("update demande set echeance='2025-10-11' where numero='MC-1002'").executeUpdate();
            var minuteur = new MinuteurDelais();
            minuteur.em = s;
            minuteur.completer();
            minuteur.completer();
            assertEquals(1L, s.createNativeQuery("select cast(sum(version) as bigint) from demande", Long.class)
                    .getSingleResult().longValue());
            s.createNativeMutationQuery("update demarche set delai_jours=30").executeUpdate();
            var lignes = agent(s, 6, CHEF, 5).consulter("", false).lignes();
            assertEquals(3, lignes.getFirst().limite().getDayOfMonth());
            assertEquals(11, lignes.getLast().limite().getDayOfMonth());
        });
    }

    @Test
    void droitsParAgentEtAnnexe() {
        verifier(s -> {
            var sara = agent(s, 3, "INSTRUCTEUR", 8);
            assertEquals(1, sara.consulter("", false).lignes().size());
            assertTrue(sara.consulter("PERMIS", false).lignes().isEmpty());
            assertEquals(2, agent(s, 3, "AGENT_GUICHET", 8).consulter("", false).lignes().size());
            assertTrue(agent(s, 3, CHEF, 8).consulter("", false).lignes().isEmpty());
            assertTrue(agent(s, 4, "REGISSEUR", 8).consulter("", false).lignes().isEmpty());
            assertTrue(agent(s, 1, "CITOYEN", 8).consulter("", false).lignes().isEmpty());
            when(sara.contexte.isCallerInRole("ADMIN")).thenReturn(true);
            assertTrue(sara.consulter("", false).lignes().isEmpty());
            s.createNativeMutationQuery("update agent set actif=false").executeUpdate();
            assertTrue(agent(s, 6, CHEF, 8).consulter("", false).lignes().isEmpty());
        });
    }

    @Test
    void autreAnnexeEtServiceDifferent() {
        verifier(s -> {
            s.createNativeMutationQuery("""
                    insert into service(code,nom) values ('AUTRE','Autre service');
                    update agent set service_id=(select id from service where code='AUTRE')
                    """).executeUpdate();
            assertTrue(agent(s, 3, "INSTRUCTEUR", 5).consulter("", false).lignes().isEmpty());
            assertTrue(agent(s, 6, CHEF, 5).consulter("", false).lignes().isEmpty());
            s.createNativeMutationQuery("""
                    insert into annexe(id,code,nom,rue,ville,code_postal)
                    values (gen_random_uuid(),'NORD','Nord','Rue B','Meknès','50000');
                    update agent set annexe_id=(select id from annexe where code='NORD')
                    """).executeUpdate();
            assertTrue(agent(s, 3, "AGENT_GUICHET", 5).consulter("", false).lignes().isEmpty());
        });
    }

    @Test
    void delegationActivePuisRevoquee() {
        verifier(s -> {
            s.createNativeMutationQuery("""
                    insert into delegation(responsable_id,instructeur_id,service_id,debut,fin_exclusive)
                    select r.id,a.id,r.service_id,now()-interval '1 hour',now()+interval '2 days'
                    from agent r cross join agent a where r.nom='Responsable' and a.nom='Sara'
                    """).executeUpdate();
            var sara = agent(s, 3, "INSTRUCTEUR", 8);
            assertEquals(2, sara.consulter("", true).retards());
            s.createNativeMutationQuery("update delegation set revoquee_le=now()").executeUpdate();
            assertEquals(1, sara.consulter("", true).retards());
        });
    }
}
