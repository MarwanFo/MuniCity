package ma.municity.service;

import jakarta.ejb.SessionContext;
import ma.municity.dto.FiltresDossiers;
import ma.municity.model.DossierRecherche;
import org.flywaydb.core.Flyway;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.*;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RechercheDossiersIT {
    private final PostgreSQLContainer db = new PostgreSQLContainer("postgres:16-alpine");
    private SessionFactory sessions;
    private static final FiltresDossiers TOUS = numero("", 1);

    @BeforeAll
    void demarrer() {
        db.start();
        Flyway.configure().dataSource(db.getJdbcUrl(), db.getUsername(), db.getPassword())
                .locations("classpath:db/migration", "classpath:acces", "classpath:recherche").load().migrate();
        sessions = new Configuration().addAnnotatedClass(DossierRecherche.class)
                .setProperty("hibernate.connection.url", db.getJdbcUrl())
                .setProperty("hibernate.connection.username", db.getUsername())
                .setProperty("hibernate.connection.password", db.getPassword()).buildSessionFactory();
    }

    @AfterAll
    void arreter() {
        if (sessions != null) sessions.close();
        db.stop();
    }

    private void isoler(Consumer<Session> test) {
        try (var s = sessions.openSession()) {
            var tx = s.beginTransaction();
            try {
                test.accept(s);
            } finally {
                tx.rollback();
            }
        }
    }

    private static FiltresDossiers numero(String texte, int page) {
        return new FiltresDossiers(texte, null, null, null, null, null, page);
    }

    private static RechercheDossiers comme(Session session, int sujet, String role) {
        var service = new RechercheDossiers();
        service.em = session;
        service.contexte = mock(SessionContext.class);
        when(service.contexte.getCallerPrincipal()).thenReturn(() -> "20000000-0000-0000-0000-00000000000" + sujet);
        when(service.contexte.isCallerInRole(role)).thenReturn(true);
        return service;
    }

    @Test
    void deuxPagesStablesSansDossierTiersDansLeTotal() {
        isoler(s -> {
            var amal = comme(s, 1, "CITOYEN");
            for (int p = 1; p <= 2; p++) {
                var page = amal.rechercher(numero("mc-2", p));
                assertEquals(12, page.total());
                assertEquals(2, page.pages());
                assertEquals(p, page.numero());
                assertEquals(IntStream.rangeClosed(p == 1 ? 1 : 11, p == 1 ? 10 : 12)
                        .mapToObj(n -> "MC-" + (2000+n)).toList(),
                        page.lignes().stream().map(RechercheDossiers.Ligne::numero).toList());
                assertEquals(page, amal.rechercher(numero("mc-2", p)));
            }
            assertEquals(2, amal.rechercher(numero("MC-2", 99)).numero());
            assertEquals(0, amal.rechercher(numero("MC-2000", 1)).total());
            assertEquals(1, comme(s, 2, "CITOYEN").rechercher(numero("MC-2", 1)).total());
        });
    }

    @Test
    void sixCriteresEtJourCivilDeCasablanca() {
        isoler(s -> {
            var agent = comme(s, 3, "AGENT_GUICHET");
            LocalDate jour = LocalDate.of(2026, 6, 2);
            var filtres = new FiltresDossiers("MC-20", "amal test", "naissance", "deposee", "sUd", jour, 1);
            var page = agent.rechercher(filtres);
            assertEquals(4, page.total());
            assertEquals(8, agent.rechercher(new FiltresDossiers("MC-20", "amal test", "naissance",
                    "accordee", "sUd", jour, 1)).total());
            assertEquals(jour, page.lignes().getFirst().date());
            assertEquals(0, agent.rechercher(new FiltresDossiers("MC-20", "Test Amal", "ACTE",
                    "DEPOSEE", "Sud", jour.minusDays(1), 1)).total());
            for (var f : List.of(
                    new FiltresDossiers("", "Aucun", "", "", "", null, 1),
                    new FiltresDossiers("", "", "Inconnue", "", "", null, 1),
                    new FiltresDossiers("", "", "", "CLOTUREE", "", null, 1),
                    new FiltresDossiers("", "", "", "", "Nord", null, 1),
                    numero("%", 1), numero("_", 1))) {
                assertEquals(0, agent.rechercher(f).total());
            }
        });
    }

    @Test
    void affectationEtDelegationSansDoublonsPuisRevocation() {
        isoler(s -> {
            var sara = comme(s, 3, "INSTRUCTEUR");
            assertEquals(1, sara.rechercher(TOUS).total());
            s.createNativeMutationQuery("""
                    INSERT INTO delegation(responsable_id,instructeur_id,service_id,debut,fin_exclusive)
                    SELECT r.id,i.id,r.service_id,now()-interval '1 day',now()+interval '1 day'
                    FROM agent r CROSS JOIN agent i WHERE r.nom='Responsable' AND i.nom='Sara'
                    """).executeUpdate();
            assertEquals(15, sara.rechercher(TOUS).total());
            s.createNativeMutationQuery("UPDATE delegation SET fin_exclusive=now()").executeUpdate();
            assertEquals(1, sara.rechercher(TOUS).total());
            s.createNativeMutationQuery("""
                    UPDATE delegation SET fin_exclusive=now()+interval '1 day',revoquee_le=now()
                    """).executeUpdate();
            assertEquals(1, sara.rechercher(TOUS).total());
            s.createNativeMutationQuery("UPDATE agent SET actif=false WHERE nom='Sara'").executeUpdate();
            assertEquals(0, sara.rechercher(TOUS).total());
        });
    }

    @Test
    void regisseurRestreintEtResponsableDesigne() {
        isoler(s -> {
            var regie = comme(s, 4, "REGISSEUR");
            var ligne = regie.rechercher(numero("MC-1001", 1)).lignes().getFirst();
            assertNotNull(ligne.frais());
            assertNull(ligne.date());
            assertNull(ligne.statut());
            assertNull(ligne.annexe());
            assertNull(ligne.demarche());
            assertEquals(0, regie.rechercher(new FiltresDossiers("", "Test", "", "", "", null, 1)).total());
            assertEquals(15, comme(s, 6, "RESPONSABLE_SERVICE").rechercher(TOUS).total());
            assertEquals(0, comme(s, 3, "RESPONSABLE_SERVICE").rechercher(TOUS).total());
            assertEquals(0, comme(s, 5, "ADMIN").rechercher(TOUS).total());
            s.createNativeMutationQuery("INSERT INTO annexe(id,code,nom,rue,ville,code_postal) " +
                    "VALUES (gen_random_uuid(),'NORD','Nord','Rue B','Meknès','50000')").executeUpdate();
            s.createNativeMutationQuery("UPDATE agent SET annexe_id=(SELECT id FROM annexe WHERE code='NORD')")
                    .executeUpdate();
            assertEquals(0, comme(s, 3, "AGENT_GUICHET").rechercher(TOUS).total());
            assertEquals(0, comme(s, 6, "RESPONSABLE_SERVICE").rechercher(TOUS).total());
            assertEquals(0, regie.rechercher(TOUS).total());
        });
    }
}
