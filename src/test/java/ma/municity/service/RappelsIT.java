package ma.municity.service;

import jakarta.jms.DeliveryMode;
import jakarta.jms.TextMessage;
import jakarta.json.Json;
import org.apache.activemq.artemis.core.config.impl.ConfigurationImpl;
import org.apache.activemq.artemis.core.server.embedded.EmbeddedActiveMQ;
import org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory;
import org.flywaydb.core.Flyway;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.*;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.io.StringReader;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RappelsIT {
    private final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");
    private SessionFactory sessions;
    private static final Instant DEBUT = Instant.parse("2035-10-08T09:00:00Z");
    private static final Instant SEUIL = DEBUT.minusSeconds(86400);
    private static final Instant JOUR = LocalDate.of(2035, 10, 7)
            .atStartOfDay(ZoneId.of("Africa/Casablanca")).toInstant();

    @BeforeAll
    void demarrer() {
        postgres.start();
        Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration", "classpath:fixtures").load().migrate();
        sessions = new Configuration()
                .setProperty("hibernate.connection.url", postgres.getJdbcUrl())
                .setProperty("hibernate.connection.username", postgres.getUsername())
                .setProperty("hibernate.connection.password", postgres.getPassword())
                .buildSessionFactory();
        modifier("""
                UPDATE creneau SET debut = '2035-10-08 09:00Z', fin = '2035-10-08 10:00Z'
                WHERE id = '30000000-0000-0000-0000-000000000001';
                INSERT INTO service(code, nom) VALUES ('RAPPEL','Rappels');
                INSERT INTO demarche(service_id, code, revision, libelle, delai_jours, frais_mad)
                SELECT id, 'RAPPEL', 1, 'Test', 8, 0 FROM service WHERE code='RAPPEL'
                """);
    }

    @AfterAll
    void fermer() {
        if (sessions != null) sessions.close();
        postgres.stop();
    }

    private void modifier(String sql) {
        sessions.inTransaction(s -> s.createNativeMutationQuery(sql).executeUpdate());
    }

    @BeforeEach
    void preparer() {
        modifier("""
                TRUNCATE evenement_sortant;
                DELETE FROM rendez_vous;
                DELETE FROM demande;
                INSERT INTO rendez_vous(id,citoyen_id,creneau_id,numero_place,capacite_creneau,statut,reserve_le)
                SELECT gen_random_uuid(),id,'30000000-0000-0000-0000-000000000001',1,1,'CONFIRME','2035-10-01'
                FROM citoyen WHERE sub_keycloak='test-a';
                INSERT INTO demande(numero,citoyen_id,annexe_id,demarche_id,statut,frais_mad,depose_le,echeance)
                SELECT 'MC-13',u.id,a.id,d.id,'EN_INSTRUCTION',0,'2035-10-01','2035-10-09'
                FROM citoyen u CROSS JOIN annexe a CROSS JOIN demarche d
                WHERE u.sub_keycloak='test-b' AND a.code='TEST' AND d.code='RAPPEL'
                """);
    }

    private void passage(Instant date) {
        sessions.inTransaction(session -> {
            var minuteur = new MinuteurRappels();
            minuteur.em = session;
            minuteur.horloge = Clock.fixed(date, ZoneOffset.UTC);
            minuteur.heures = 24;
            minuteur.jours = 2;
            minuteur.planifier();
        });
    }

    private long nombre() {
        return sessions.fromTransaction(s -> s.createNativeQuery(
                "SELECT count(*) FROM evenement_sortant", Long.class).getSingleResult());
    }

    @Test
    void seuilsInclusifsSansDoublon() {
        passage(JOUR.minusSeconds(1));
        assertEquals(0, nombre());
        passage(JOUR);
        assertEquals(1, nombre());
        passage(SEUIL.minusSeconds(1));
        assertEquals(1, nombre());
        passage(SEUIL);
        passage(SEUIL.plusSeconds(60));
        assertEquals(2, nombre());
    }

    @Test
    void repriseEtFinDeValidite() {
        passage(DEBUT);
        assertEquals(1, nombre());
        modifier("TRUNCATE evenement_sortant");
        Instant fin = LocalDate.of(2035, 10, 10).atStartOfDay(ZoneId.of("Africa/Casablanca")).toInstant();
        passage(fin.minusSeconds(1));
        assertEquals(1, nombre());
        modifier("TRUNCATE evenement_sortant");
        passage(fin);
        assertEquals(0, nombre());
    }

    @Test
    void statutsNonEligiblesEtDossierSansEcheance() {
        modifier("UPDATE rendez_vous SET statut='RESERVE'; UPDATE demande SET statut='REJETEE'");
        passage(SEUIL);
        modifier("UPDATE rendez_vous SET statut='ANNULE'; UPDATE demande SET statut='DEPOSEE', echeance=NULL");
        passage(SEUIL);
        assertEquals(0, nombre());
    }

    @Test
    void deuxNoeudsEtReportDeDate() throws Exception {
        try (var pool = Executors.newFixedThreadPool(2)) {
            var un = pool.submit(() -> passage(SEUIL));
            var deux = pool.submit(() -> passage(SEUIL));
            un.get(15, TimeUnit.SECONDS);
            deux.get(15, TimeUnit.SECONDS);
        }
        assertEquals(2, nombre());
        modifier("UPDATE demande SET echeance = '2035-10-10'");
        passage(DEBUT);
        assertEquals(3, nombre());
    }

    private void publier(PublicationJms publication) {
        publier(publication, SEUIL);
    }

    private void publier(PublicationJms publication, Instant date) {
        sessions.inTransaction(s -> {
            var relais = new RelaisEvenements();
            relais.em = s;
            relais.horloge = Clock.fixed(date, ZoneOffset.UTC);
            relais.publication = publication;
            relais.publier();
        });
    }

    @Test
    void pasDeRappelPerimeApresPanne() {
        passage(SEUIL);
        var publication = new PublicationJms("vm://10", null, null) {
            @Override public boolean envoyer(String corps, String correlation) {
                return fail("Rappel expiré après reprise");
            }
        };
        publier(publication, LocalDate.of(2035, 10, 10).atStartOfDay(ZoneId.of("Africa/Casablanca")).toInstant());
        assertEquals(2, nombre());
    }

    @Test
    void annulationAvantPublication() {
        passage(SEUIL);
        modifier("UPDATE rendez_vous SET statut='ANNULE'; UPDATE demande SET statut='ACCEPTEE'");
        var publication = new PublicationJms("vm://10", null, null) {
            @Override public boolean envoyer(String corps, String correlation) {
                return fail("Rappel obsolète");
            }
        };
        publier(publication);
    }

    @Test
    void artemisRecoitUnMessagePersistantParRappel() throws Exception {
        passage(SEUIL);
        var broker = new EmbeddedActiveMQ().setConfiguration(new ConfigurationImpl()
                .setPersistenceEnabled(false).setSecurityEnabled(false)
                .addAcceptorConfiguration("test", "vm://10"));
        var publication = new PublicationJms("vm://10", null, null);
        broker.start();
        try (var client = new ActiveMQConnectionFactory("vm://10");
             var contexte = client.createContext();
             var reception = contexte.createConsumer(contexte.createTopic("municity.events"))) {
            publier(publication);
            publier(publication);
            passage(SEUIL.plusSeconds(1));
            publier(publication);
            var types = new HashSet<String>();
            for (int i = 0; i < 2; i++) {
                var message = assertInstanceOf(TextMessage.class, reception.receive(3000));
                assertEquals(DeliveryMode.PERSISTENT, message.getJMSDeliveryMode());
                try (var lecteur = Json.createReader(new StringReader(message.getText()))) {
                    var json = lecteur.readObject();
                    assertEquals(message.getJMSCorrelationID(), json.getString("correlationId"));
                    types.add(json.getString("type"));
                    if ("AppointmentReminder".equals(json.getString("type"))) {
                        assertEquals(DEBUT, Instant.parse(json.getString("startsAt")));
                        assertEquals("amal@example.test", json.getString("recipientEmail"));
                    } else {
                        assertEquals("2035-10-09", json.getString("dueDate"));
                        assertEquals("bilal@example.test", json.getString("recipientEmail"));
                    }
                }
            }
            assertEquals(Set.of("AppointmentReminder", "ApplicationDeadlineReminder"), types);
            assertNull(reception.receiveNoWait());
        } finally {
            publication.fermer();
            broker.stop();
        }
    }
}
