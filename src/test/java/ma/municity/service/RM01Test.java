package ma.municity.service;

import org.flywaydb.core.Flyway;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.apache.activemq.artemis.core.config.impl.ConfigurationImpl;
import org.apache.activemq.artemis.core.server.embedded.EmbeddedActiveMQ;
import org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory;
import jakarta.jms.TextMessage;
import jakarta.json.Json;
import java.io.StringReader;
import org.junit.jupiter.api.*;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RM01Test {
    final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");
    final UUID creneau = UUID.fromString("30000000-0000-0000-0000-000000000001");
    final UUID initial = UUID.randomUUID();
    final Instant limite = Instant.parse("2030-10-06T08:00:00Z");
    SessionFactory sessions;

    @BeforeAll
    void ouvrir() {
        postgres.start();
        Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration", "classpath:fixtures").load().migrate();
        sessions = new Configuration()
                .setProperty("hibernate.connection.url", postgres.getJdbcUrl())
                .setProperty("hibernate.connection.username", postgres.getUsername())
                .setProperty("hibernate.connection.password", postgres.getPassword())
                .buildSessionFactory();
    }

    @AfterAll
    void fermer() {
        if (sessions != null) sessions.close();
        postgres.stop();
    }

    @BeforeEach
    void preparer() throws Exception {
        try (var connexion = postgres.createConnection(""); var s = connexion.createStatement()) {
            s.execute("TRUNCATE rendez_vous, liste_attente, evenement_sortant");
            s.execute("""
                    UPDATE creneau SET debut = '2030-10-08 08:00Z', fin = '2030-10-08 09:00Z'
                    WHERE capacite = 1
                    """);
            s.execute("""
                    INSERT INTO rendez_vous (id, citoyen_id, creneau_id, numero_place,
                                             capacite_creneau, statut, reserve_le)
                    SELECT '%s', id, '%s', 1, 1, 'RESERVE', '2030-10-01 09:00Z' FROM citoyen WHERE sub_keycloak='test-a'
                    """.formatted(initial, creneau));
        }
    }

    <T> T a(Instant date, Function<ListeAttenteService, T> travail) {
        return sessions.fromTransaction(session -> {
            var service = new ListeAttenteService();
            service.em = session;
            service.horloge = Clock.fixed(date, ZoneOffset.UTC);
            return travail.apply(service);
        });
    }

    UUID offre(String sujet) {
        return sessions.fromTransaction(s -> s.createNativeQuery("""
                SELECT r.id FROM rendez_vous r JOIN citoyen u ON u.id = r.citoyen_id
                WHERE u.sub_keycloak = :sujet AND r.statut = 'RESERVE'
                """, UUID.class).setParameter("sujet", sujet).getSingleResult());
    }

    void verifierMessages(String attendus) {
        String resultat = sessions.fromTransaction(s -> s.createNativeQuery("""
                SELECT coalesce(string_agg(type, ',' ORDER BY type), '') FROM evenement_sortant
                """, String.class).getSingleResult());
        assertEquals(attendus, resultat);
    }

    void file() {
        a(limite.minusSeconds(1), s -> {
            assertFalse(s.inscrire("test-a", creneau));
            assertFalse(s.inscrire("test-b", UUID.randomUUID()));
            assertFalse(s.inscrire("test-b", UUID.fromString("30000000-0000-0000-0000-000000000002")));
            assertTrue(s.inscrire("test-c", creneau));
            assertFalse(s.inscrire("test-c", creneau));
            assertTrue(s.inscrire("test-b", creneau));
            return null;
        });
    }

    @Test
    void fifoExpirationEtConfirmation() {
        file();
        assertEquals(false, a(limite.minusSeconds(1), ListeAttenteService::traiterProchaine));
        assertEquals(false, a(limite, s -> s.confirmer("test-a", initial)));
        assertEquals(true, a(limite, ListeAttenteService::traiterProchaine));
        UUID premiere = offre("test-c");
        Instant fin = limite.plusSeconds(43200);
        assertEquals(false, a(fin.minusSeconds(1), ListeAttenteService::traiterProchaine));
        assertEquals(false, a(fin, s -> s.confirmer("test-c", premiere)));
        assertEquals(true, a(fin, ListeAttenteService::traiterProchaine));
        UUID seconde = offre("test-b");
        assertEquals(false, a(fin, s -> s.confirmer("test-c", seconde)));
        assertEquals(true, a(fin, s -> s.confirmer("test-b", seconde)));
        assertEquals(true, a(fin, s -> s.confirmer("test-b", seconde)));
        assertEquals(false, a(fin.plusSeconds(43200), ListeAttenteService::traiterProchaine));
        verifierMessages("AppointmentBooked,AppointmentCancelled,AppointmentOffered,AppointmentOffered");
    }

    @Test
    void confirmationAvantSeuil() {
        assertEquals(true, a(limite.minusSeconds(1), s -> s.confirmer("test-a", initial)));
        assertEquals(false, a(limite, ListeAttenteService::traiterProchaine));
        verifierMessages("");
    }

    @Test
    void reservationTardive() {
        sessions.inTransaction(s -> {
            s.createNativeMutationQuery("""
                    UPDATE rendez_vous SET reserve_le = '2030-10-07 10:00Z'
                    """).executeUpdate();
        });
        assertEquals(false, a(limite.plusSeconds(100000), ListeAttenteService::traiterProchaine));
        assertEquals(true, a(limite.plusSeconds(100000), s -> s.confirmer("test-a", initial)));
        verifierMessages("");
    }

    @Test
    void autreAnnexeIgnoree() {
        sessions.inTransaction(s -> {
            s.createNativeMutationQuery("""
                    INSERT INTO annexe (id,code,nom,rue,ville,code_postal)
                    VALUES (gen_random_uuid(),'B','Autre','Rue B','Fès','30000')
                    """).executeUpdate();
            s.createNativeMutationQuery("""
                    INSERT INTO liste_attente (annexe_id,citoyen_id)
                    SELECT a.id,u.id FROM annexe a CROSS JOIN citoyen u
                    WHERE a.code='B' AND u.sub_keycloak='test-b'
                    """).executeUpdate();
        });
        assertEquals(true, a(limite, ListeAttenteService::traiterProchaine));
        verifierMessages("AppointmentCancelled");
    }

    @Test
    void repriseAvecMoinsDeDouzeHeures() {
        file();
        Instant debut = limite.plusSeconds(48 * 3600);
        assertEquals(true, a(debut.minusSeconds(60), ListeAttenteService::traiterProchaine));
        UUID id = offre("test-c");
        assertEquals(false, a(debut, s -> s.confirmer("test-c", id)));
        assertEquals(true, a(debut, ListeAttenteService::traiterProchaine));
        assertEquals(false, a(debut, ListeAttenteService::traiterProchaine));
        verifierMessages("AppointmentCancelled,AppointmentOffered");
    }

    @Test
    void fileVideEtRejeu() {
        assertEquals(true, a(limite, ListeAttenteService::traiterProchaine));
        assertEquals(false, a(limite, ListeAttenteService::traiterProchaine));
        verifierMessages("AppointmentCancelled");
    }

    @Test
    void offreTransmiseSurArtemisAvecDateLimite() throws Exception {
        file();
        a(limite, service -> {
            var minuteur = new MinuteurAttente();
            minuteur.service = service;
            minuteur.verifier();
            return null;
        });
        var broker = new EmbeddedActiveMQ().setConfiguration(new ConfigurationImpl()
                .setPersistenceEnabled(false).setSecurityEnabled(false)
                .addAcceptorConfiguration("test", "vm://13"));
        var publication = new PublicationJms("vm://13", null, null);
        broker.start();
        try (var client = new ActiveMQConnectionFactory("vm://13");
             var contexte = client.createContext();
             var reception = contexte.createConsumer(contexte.createTopic("municity.events"))) {
            for (int i = 0; i < 3; i++) {
                sessions.inTransaction(session -> {
                    var relais = new RelaisEvenements();
                    relais.em = session;
                    relais.publication = publication;
                    relais.publier();
                });
            }
            var types = new java.util.HashSet<String>();
            for (int i = 0; i < 2; i++) {
                var message = assertInstanceOf(TextMessage.class, reception.receive(3000));
                try (var lecteur = Json.createReader(new StringReader(message.getText()))) {
                    var json = lecteur.readObject();
                    types.add(json.getString("type"));
                    if ("AppointmentOffered".equals(json.getString("type"))) {
                        assertEquals(offre("test-c").toString(), json.getString("appointmentId"));
                        assertEquals(limite.plusSeconds(43200), Instant.parse(json.getString("expiresAt")));
                    } else {
                        assertEquals("UNCONFIRMED", json.getString("reasonCode"));
                    }
                }
            }
            assertEquals(java.util.Set.of("AppointmentCancelled", "AppointmentOffered"), types);
            assertNull(reception.receiveNoWait());
        } finally {
            publication.fermer();
            broker.stop();
        }
    }

    @Test
    void deuxMinuteursEtRollback() throws Exception {
        file();
        assertThrows(IllegalStateException.class, () -> a(limite, s -> {
            s.traiterProchaine();
            throw new IllegalStateException("rollback");
        }));
        verifierMessages("");
        try (var pool = Executors.newFixedThreadPool(2)) {
            var premier = pool.submit(() -> a(limite, ListeAttenteService::traiterProchaine));
            var second = pool.submit(() -> a(limite, ListeAttenteService::traiterProchaine));
            assertNotEquals(premier.get(), second.get());
        }
        assertNotNull(offre("test-c"));
        verifierMessages("AppointmentCancelled,AppointmentOffered");
    }
}
