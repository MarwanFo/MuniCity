package ma.municity.service;

import jakarta.ejb.SessionContext;
import jakarta.jms.DeliveryMode;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import ma.municity.config.Correlation;
import ma.municity.service.CompletudeService.Refus;
import org.apache.activemq.artemis.core.config.impl.ConfigurationImpl;
import org.apache.activemq.artemis.core.server.embedded.EmbeddedActiveMQ;
import org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory;
import org.flywaydb.core.Flyway;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.hibernate.validator.messageinterpolation.ParameterMessageInterpolator;
import org.junit.jupiter.api.*;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RM02Test {
    private static final String DOSSIER = "MC-1001";
    private static final String SARA = "20000000-0000-0000-0000-000000000003";
    private static final String CHEF = "20000000-0000-0000-0000-000000000006";
    private static final String MOTIF = "Original attendu au guichet demain.";
    private final PostgreSQLContainer db = new PostgreSQLContainer("postgres:16-alpine");
    private SessionFactory sessions;
    private ValidatorFactory validation;

    @BeforeAll
    void demarrer() {
        db.start();
        Flyway.configure().dataSource(db.getJdbcUrl(), db.getUsername(), db.getPassword())
                .locations("classpath:db/migration", "classpath:acces", "classpath:pieces").load().migrate();
        sessions = new Configuration().setProperty("hibernate.connection.url", db.getJdbcUrl())
                .setProperty("hibernate.connection.username", db.getUsername())
                .setProperty("hibernate.connection.password", db.getPassword()).buildSessionFactory();
        validation = Validation.byDefaultProvider().configure()
                .messageInterpolator(new ParameterMessageInterpolator()).buildValidatorFactory();
    }

    @AfterAll
    void arreter() {
        if (validation != null) validation.close();
        if (sessions != null) sessions.close();
        db.stop();
    }

    private void sql(String texte) {
        sessions.inTransaction(s -> s.createNativeMutationQuery(texte).executeUpdate());
    }

    @BeforeEach
    void reinitialiser() {
        sql("DELETE FROM derogation_completude");
        sql("DELETE FROM piece_justificative");
        sql("UPDATE demande SET statut='EN_COURS', version=0");
        sql("UPDATE agent SET actif=true");
    }

    private CompletudeService service(Session s, String sub, String... roles) {
        var service = new CompletudeService();
        service.em = s;
        service.contexte = mock(SessionContext.class);
        when(service.contexte.getCallerPrincipal()).thenReturn(() -> sub);
        for (String role : roles) when(service.contexte.isCallerInRole(role)).thenReturn(true);
        service.validation = validation.getValidator();
        service.correlation = new Correlation();
        service.correlation.reprendre("controle-08");
        return service;
    }

    private CompletudeService responsable(Session s) {
        return service(s, CHEF, "RESPONSABLE_SERVICE");
    }

    private CompletudeService sara(Session s) {
        return service(s, SARA, "INSTRUCTEUR");
    }

    private void deposer(String code, Integer jours) {
        sessions.inTransaction(s -> s.createNativeMutationQuery("""
                INSERT INTO piece_justificative(demande_id,type_piece_id,cle_stockage,mime,taille_octets,expire_le)
                SELECT d.id,t.id,gen_random_uuid(),'application/pdf',15,
                       CAST(CURRENT_TIMESTAMP AT TIME ZONE 'Africa/Casablanca' AS date)+CAST(?1 AS integer)
                FROM demande d CROSS JOIN type_piece t WHERE d.numero='MC-1001' AND t.code=?2
                """).setParameter(1, jours).setParameter(2, code).executeUpdate());
    }

    private void refuser(int statut, String cle, java.util.function.Consumer<Session> operation) {
        var refus = assertThrows(Refus.class, () -> sessions.inTransaction(operation));
        assertEquals(statut, refus.statut);
        assertEquals(cle, refus.getMessage());
    }

    private long nombre() {
        return sessions.fromTransaction(s -> s.createNativeQuery(
                "SELECT count(*) FROM derogation_completude", Long.class).getSingleResult());
    }

    @Test
    void absenceExpirationRemplacementEtDateLimite() {
        refuser(409, "bloque", s -> sara(s).exigerCompletude(DOSSIER));
        deposer("ATTESTATION", -1);
        refuser(409, "bloque", s -> sara(s).exigerCompletude(DOSSIER));
        deposer("ATTESTATION", 0);
        sessions.inTransaction(s -> sara(s).exigerCompletude(DOSSIER));
        refuser(409, "modifie", s -> responsable(s).deroger(DOSSIER, 0, MOTIF));
        deposer("LETTRE", -1);
        refuser(409, "bloque", s -> sara(s).exigerCompletude(DOSSIER));
        deposer("LETTRE", null);
        sessions.inTransaction(s -> sara(s).exigerCompletude(DOSSIER));
        assertEquals(0, nombre());
    }

    @Test
    void justificationEtAffectationObligatoires() {
        for (String motif : new String[]{null, "", " \n\t\u00a0", "x".repeat(1001)}) {
            refuser(400, "motif", s -> responsable(s).deroger(DOSSIER, 0, motif));
        }
        refuser(409, "modifie", s -> responsable(s).deroger(DOSSIER, 1, MOTIF));
        refuser(409, "sansAgent", s -> responsable(s).deroger("MC-1002", 0, MOTIF));
        sql("UPDATE agent SET actif=false WHERE nom='Sara'");
        refuser(409, "sansAgent", s -> responsable(s).deroger(DOSSIER, 0, MOTIF));
        assertEquals(0, nombre());
    }

    @Test
    void accesInterditEtDossierHorsPerimetre() {
        refuser(403, "interdit", s -> sara(s).deroger(DOSSIER, 0, MOTIF));
        refuser(403, "interdit", s -> service(s, CHEF, "CITOYEN").consulter(DOSSIER));
        for (String role : new String[]{"ADMIN","REGISSEUR"}) {
            refuser(403, "interdit", s -> service(s, CHEF, role, "RESPONSABLE_SERVICE").numeros());
        }
        refuser(404, "introuvable", s -> service(s, SARA, "RESPONSABLE_SERVICE").deroger(DOSSIER, 0, MOTIF));
        refuser(404, "introuvable", s -> sara(s).consulter("MC-1002"));
        sessions.inTransaction(s -> assertEquals(java.util.List.of(DOSSIER), sara(s).numeros()));
        sql("UPDATE demande SET statut='CLOTUREE'");
        refuser(404, "introuvable", s -> responsable(s).deroger(DOSSIER, 0, MOTIF));
        assertEquals(0, nombre());
    }

    @Test
    void annulationAtomiqueEtDoubleClic() throws Exception {
        try (var s = sessions.openSession()) {
            var tx = s.beginTransaction();
            responsable(s).deroger(DOSSIER, 0, MOTIF);
            tx.rollback();
        }
        assertEquals(0, nombre());
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(this::essayer);
            var b = pool.submit(this::essayer);
            assertNotEquals(a.get(8, TimeUnit.SECONDS), b.get(8, TimeUnit.SECONDS));
        }
        assertEquals(1, nombre());
        sessions.inTransaction(s -> {
            sara(s).exigerCompletude(DOSSIER);
            assertTrue(sara(s).consulter(DOSSIER).reserve());
            assertEquals(MOTIF, s.createNativeQuery("""
                    SELECT r.justification FROM derogation_completude r JOIN demande d ON d.id=r.demande_id
                    WHERE d.statut='SOUS_RESERVE' AND d.version=1 AND d.responsable_id=r.responsable_id
                    """, String.class).getSingleResult());
        });
    }

    private boolean essayer() {
        try {
            sessions.inTransaction(s -> responsable(s).deroger(DOSSIER, 0, MOTIF));
            return true;
        } catch (Refus refus) {
            assertEquals(409, refus.statut);
            return false;
        }
    }

    private void publier(CanalInstructeur canal) {
        sessions.inTransaction(s -> {
            var relais = new AlertesCompletude();
            relais.em = s;
            relais.canal = canal;
            relais.publier();
        });
    }

    @Test
    void alertePersistanteCibleeApresPanneEtRejeu() throws Exception {
        sessions.inTransaction(s -> responsable(s).deroger(DOSSIER, 0, MOTIF));
        var canal = new CanalInstructeur("vm://8", null, null);
        canal.reception = new ReceptionAlerte() {
            @Override public void enregistrer(String id, String destinataire) {
                sessions.inTransaction(s -> {
                    em = s;
                    super.enregistrer(id, destinataire);
                });
            }
        };
        var broker = new EmbeddedActiveMQ().setConfiguration(new ConfigurationImpl()
                .setPersistenceEnabled(false).setSecurityEnabled(false).addAcceptorConfiguration("test", "vm://8"));
        try {
            publier(canal);
            String id = sessions.fromTransaction(s -> s.createNativeQuery("""
                    SELECT CAST(id AS text) FROM derogation_completude
                    WHERE publiee_le IS NULL AND prochaine_tentative>accordee_le AND tentatives=1
                    """, String.class).getSingleResult());
            broker.start();
            sql("UPDATE derogation_completude SET prochaine_tentative=now()");
            publier(canal);
            publier(canal);
            try (var client = new ActiveMQConnectionFactory("vm://8"); var jms = client.createContext();
                 var navigateur = jms.createBrowser(jms.createQueue(CanalInstructeur.FILE))) {
                var messages = navigateur.getEnumeration();
                var message = assertInstanceOf(jakarta.jms.TextMessage.class, messages.nextElement());
                assertEquals(id, message.getText());
                assertEquals(DeliveryMode.PERSISTENT, message.getJMSDeliveryMode());
                assertEquals(SARA, message.getStringProperty("instructeurId"));
                assertEquals("controle-08", message.getJMSCorrelationID());
                assertFalse(messages.hasMoreElements());
            }
            assertThrows(IllegalArgumentException.class, () -> canal.reception.enregistrer(id, CHEF));
            sessions.inTransaction(s -> assertFalse(sara(s).consulter(DOSSIER).alerte()));
            canal.recevoir();
            canal.reception.enregistrer(id, SARA);
            sessions.inTransaction(s -> {
                assertTrue(sara(s).consulter(DOSSIER).alerte());
                assertFalse(responsable(s).consulter(DOSSIER).alerte());
            });
        } finally {
            canal.fermer();
            broker.stop();
        }
    }
}
