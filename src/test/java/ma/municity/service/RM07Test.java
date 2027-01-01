package ma.municity.service;

import jakarta.jms.DeliveryMode;
import jakarta.jms.TextMessage;
import jakarta.json.Json;
import ma.municity.config.Correlation;
import ma.municity.model.Annexe;
import ma.municity.model.Citoyen;
import ma.municity.model.Creneau;
import ma.municity.model.Foyer;
import ma.municity.model.RendezVous;
import ma.municity.service.ReservationRefusee.Motif;
import org.apache.activemq.artemis.core.config.impl.ConfigurationImpl;
import org.apache.activemq.artemis.core.server.embedded.EmbeddedActiveMQ;
import org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory;
import org.flywaydb.core.Flyway;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.io.StringReader;
import java.sql.SQLException;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RM07Test {

    private static final UUID AMAL = UUID.fromString("20000000-0000-0000-0000-000000000001");
    private static final UUID BILAL = UUID.fromString("20000000-0000-0000-0000-000000000002");
    private static final UUID CHAIMA = UUID.fromString("20000000-0000-0000-0000-000000000003");
    private static final UUID UNE_PLACE = UUID.fromString("30000000-0000-0000-0000-000000000001");
    private static final UUID DEUX_PLACES = UUID.fromString("30000000-0000-0000-0000-000000000002");
    private static final UUID PASSE = UUID.fromString("30000000-0000-0000-0000-000000000003");

    private final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");
    private SessionFactory sessions;

    @BeforeAll
    void demarrer() {
        postgres.start();
        Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration", "classpath:fixtures", "classpath:instruction")
                .load().migrate();

        sessions = new Configuration()
                .addAnnotatedClass(ma.municity.model.DossierInstruction.class)
                .addAnnotatedClass(Annexe.class)
                .addAnnotatedClass(Citoyen.class)
                .addAnnotatedClass(Creneau.class)
                .addAnnotatedClass(Foyer.class)
                .addAnnotatedClass(RendezVous.class)
                .setProperty("hibernate.connection.url", postgres.getJdbcUrl())
                .setProperty("hibernate.connection.username", postgres.getUsername())
                .setProperty("hibernate.connection.password", postgres.getPassword())
                .setProperty("hibernate.hbm2ddl.auto", "validate")
                .buildSessionFactory();
    }

    @AfterAll
    void arreter() {
        if (sessions != null) {
            sessions.close();
        }
        postgres.stop();
    }

    @BeforeEach
    void viderReservations() throws SQLException {
        executer("DELETE FROM evenement_sortant");
        executer("DELETE FROM rendez_vous");
    }

    @Test
    void disponibilitesEtConfirmationRespectentLeCitoyenConnecte() throws SQLException {
        UUID reservation = reserver(AMAL, DEUX_PLACES);
        sessions.inTransaction(em -> {
            var service = new ReservationService();
            service.em = em;
            assertEquals(AMAL, service.citoyenId("test-a"));
            assertNull(service.citoyenId("inconnu"));
            assertEquals(DEUX_PLACES, service.creneauReserve(reservation, AMAL));
            assertNull(service.creneauReserve(reservation, BILAL));
            var liste = service.creneauxAVenir(AMAL);
            assertEquals(2, liste.size());
            assertEquals(UNE_PLACE, liste.getFirst().id());
            assertEquals("Annexe test", liste.getFirst().getAnnexe());
            assertEquals("Meknès", liste.getFirst().getVille());
            assertEquals(LocalTime.of(9, 0), liste.getFirst().debut().atOffset(ZoneOffset.UTC).toLocalTime());
            assertEquals(LocalTime.of(11, 0), liste.getLast().debut().atOffset(ZoneOffset.UTC).toLocalTime());
            assertFalse(liste.getFirst().getJour().isBlank());
            assertEquals(1, liste.getFirst().getRestantes());
            assertEquals(1, liste.getLast().getRestantes());
            assertTrue(liste.getLast().isReserve());
            assertFalse(service.creneauxAVenir(null).getLast().isReserve());
            assertFalse(service.creneauxAVenir(BILAL).getLast().isReserve());
        });
        executer("UPDATE rendez_vous SET statut = 'ANNULE'");
        sessions.inTransaction(em -> {
            var service = new ReservationService();
            service.em = em;
            assertNull(service.creneauReserve(reservation, AMAL));
            assertEquals(2, service.creneauxAVenir(AMAL).getLast().getRestantes());
        });
    }

    @Test
    void deuxCitoyensSurLaDernierePlaceUnSeulSucces() throws Exception {
        UUID gagnant;
        UUID reservation;
        try (var pool = Executors.newFixedThreadPool(2)) {
            Future<Optional<UUID>> premier;
            Future<Optional<UUID>> second;
            // Les deux transactions doivent attendre la même ligne avant de les libérer.
            try (var verrou = postgres.createConnection("");
                 var requete = verrou.prepareStatement("SELECT id FROM creneau WHERE id = ? FOR UPDATE")) {
                verrou.setAutoCommit(false);
                requete.setObject(1, UNE_PLACE);
                try (var ligne = requete.executeQuery()) {
                    assertTrue(ligne.next());
                }
                premier = pool.submit(() -> tenter(AMAL));
                second = pool.submit(() -> tenter(BILAL));
                attendreDeuxTransactionsBloquees("creneau");
                verrou.commit();
            }

            var amal = premier.get(10, TimeUnit.SECONDS);
            var bilal = second.get(10, TimeUnit.SECONDS);
            assertNotEquals(amal.isPresent(), bilal.isPresent(), "Il faut exactement un succès.");
            gagnant = amal.isPresent() ? AMAL : BILAL;
            reservation = amal.or(() -> bilal).orElseThrow();
        }

        try (var connexion = postgres.createConnection("");
             var requete = connexion.createStatement();
             var lignes = requete.executeQuery("SELECT id, citoyen_id, numero_place, statut FROM rendez_vous")) {
            assertTrue(lignes.next());
            assertEquals(gagnant, lignes.getObject("citoyen_id", UUID.class));
            assertEquals(reservation, lignes.getObject("id", UUID.class));
            assertEquals(1, lignes.getInt("numero_place"));
            assertEquals("RESERVE", lignes.getString("statut"));
            assertFalse(lignes.next());
        }
        assertEquals(1, nombreEvenements());
    }

    @Test
    void unRollbackLibereLaPlaceDansLaBonneAnnexe() {
        try (var em = sessions.openSession()) {
            var transaction = em.beginTransaction();
            var annexe = em.find(Creneau.class, UNE_PLACE).getAnnexe();
            assertEquals("Annexe test", annexe.getNom());
            assertEquals(UUID.fromString("10000000-0000-0000-0000-000000000001"), annexe.getId());
            var service = new ReservationService();
            service.em = em;
            service.correlation = new Correlation();
            service.reserver(AMAL, UNE_PLACE);
            em.flush();
            assertEquals(0, nombreEvenements(), "Un autre traitement ne voit rien avant commit.");
            transaction.rollback();
        }
        assertEquals(0, nombreEvenements());
        assertNotNull(reserver(BILAL, UNE_PLACE));
    }

    private long nombreEvenements() {
        return sessions.fromTransaction(em -> em.createNativeQuery(
                "SELECT count(*) FROM evenement_sortant", Long.class).getSingleResult());
    }

    @Test
    void publicationPersistanteApresPanneArtemis() throws Exception {
        UUID reservation = reserver(AMAL, UNE_PLACE);
        refuser(BILAL, UNE_PLACE, Motif.CRENEAU_COMPLET);
        assertEquals(1, nombreEvenements());
        var publication = new PublicationJms("vm://6", null, null);
        var broker = new EmbeddedActiveMQ().setConfiguration(new ConfigurationImpl()
                .setPersistenceEnabled(false).setSecurityEnabled(false)
                .addAcceptorConfiguration("test", "vm://6"));
        try {
            publier(publication); // Broker arrêté, la réservation reste acquise.
            UUID eventId = sessions.fromTransaction(em -> em.createNativeQuery("""
                    SELECT id FROM evenement_sortant
                    WHERE publie_le IS NULL AND tentatives = 1 AND prochaine_tentative > cree_le
                    """, UUID.class).getSingleResult());
            broker.start();
            try (var client = new ActiveMQConnectionFactory("vm://6");
                 var contexte = client.createContext()) {
                contexte.setClientID("test-a06");
                var topic = contexte.createTopic("municity.events");
                contexte.createDurableConsumer(topic, "reservations").close();
                executer("UPDATE evenement_sortant SET prochaine_tentative = now()");
                publier(publication);
                publier(publication);
                try (var abonnement = contexte.createDurableConsumer(topic, "reservations")) {
                    var message = assertInstanceOf(TextMessage.class, abonnement.receive(3000));
                    assertEquals(DeliveryMode.PERSISTENT, message.getJMSDeliveryMode());
                    assertEquals("guichet-06", message.getJMSCorrelationID());
                    try (var lecteur = Json.createReader(new StringReader(message.getText()))) {
                        var json = lecteur.readObject();
                        assertEquals(10, json.size());
                        assertEquals(1, json.getInt("version"));
                        assertEquals("AppointmentBooked", json.getString("type"));
                        assertEquals(eventId.toString(), json.getString("eventId"));
                        assertEquals("guichet-06", json.getString("correlationId"));
                        assertEquals(reservation.toString(), json.getString("appointmentId"));
                        assertEquals(AMAL.toString(), json.getString("citizenId"));
                        assertEquals("amal@example.test", json.getString("recipientEmail"));
                        assertEquals("10000000-0000-0000-0000-000000000001", json.getString("annexId"));
                        var debut = sessions.fromTransaction(em -> em.find(Creneau.class, UNE_PLACE).getDebut());
                        assertEquals(debut.toString(), json.getString("startsAt"));
                        assertTrue(debut.isAfter(java.time.Instant.parse(json.getString("occurredAt"))));
                    }
                    assertNull(abonnement.receive(250));
                }
            }
            sessions.inTransaction(em -> assertEquals(eventId, em.createNativeQuery("""
                    SELECT id FROM evenement_sortant WHERE publie_le IS NOT NULL AND tentatives = 2
                    """, UUID.class).getSingleResult()));
        } finally {
            publication.fermer();
            broker.stop();
        }
    }

    private void publier(PublicationJms publication) {
        sessions.inTransaction(em -> {
            var relais = new RelaisEvenements();
            relais.em = em;
            relais.publication = publication;
            relais.publier();
        });
    }

    @Test
    void repriseDuMemeMessageSiLeMarquageEchoueApresEnvoi() {
        reserver(AMAL, UNE_PLACE);
        publier(new PublicationJms(null, null, null));
        var publication = mock(PublicationJms.class);
        when(publication.active()).thenReturn(true);
        when(publication.envoyer(anyString(), anyString())).thenReturn(true);
        try (var em = sessions.openSession()) {
            var transaction = em.beginTransaction();
            var relais = new RelaisEvenements();
            relais.em = em;
            relais.publication = publication;
            relais.publier();
            publier(publication); // Le second nœud saute la ligne verrouillée.
            verify(publication).envoyer(anyString(), eq("guichet-06"));
            transaction.rollback();
        }
        publier(publication);
        var messages = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(publication, times(2)).envoyer(messages.capture(), eq("guichet-06"));
        assertEquals(messages.getAllValues().getFirst(), messages.getAllValues().getLast());
    }

    @Test
    void deuxPlacesDistinctesEtReutilisationApresAnnulation() throws SQLException {
        UUID premiere = reserver(AMAL, DEUX_PLACES);
        refuser(AMAL, DEUX_PLACES, Motif.DEJA_RESERVE);
        UUID seconde = reserver(BILAL, DEUX_PLACES);
        assertNotEquals(premiere, seconde);
        executer("UPDATE rendez_vous SET statut = 'CONFIRME' WHERE numero_place = 2");
        refuser(CHAIMA, DEUX_PLACES, Motif.CRENEAU_COMPLET);

        executer("UPDATE rendez_vous SET statut = 'ANNULE' WHERE numero_place = 1");
        UUID nouvelle = reserver(AMAL, DEUX_PLACES);
        assertNotEquals(premiere, nouvelle);
        sessions.inTransaction(em -> {
            RendezVous rdv = em.find(RendezVous.class, nouvelle);
            assertEquals(1, rdv.getNumeroPlace());
            assertEquals(AMAL, rdv.getCitoyenId());
            assertEquals(2, em.find(RendezVous.class, seconde).getNumeroPlace());
            assertNotNull(em.find(RendezVous.class, premiere));
        });
    }

    @Test
    void aucunRendezVousSurUnCreneauPasseOuInconnu() {
        refuser(AMAL, PASSE, Motif.CRENEAU_COMMENCE);
        refuser(AMAL, UUID.randomUUID(), Motif.CRENEAU_INCONNU);
        refuser(UUID.randomUUID(), UNE_PLACE, Motif.CITOYEN_INCONNU);
        sessions.inTransaction(em -> assertEquals(0L,
                em.createQuery("select count(r) from RendezVous r", Long.class).getSingleResult()));
    }

    @Test
    void postgresProtegeLaCapaciteMemeHorsDuService() throws SQLException {
        reserver(AMAL, DEUX_PLACES);
        verifierContrainte(BILAL, 1, 2, "uq_place_active");
        verifierContrainte(AMAL, 2, 2, "uq_citoyen_actif");
        verifierContrainte(BILAL, 3, 2, "place_dans_capacite");
        verifierContrainte(BILAL, 3, 3, "fk_capacite_creneau");
    }

    private void verifierContrainte(UUID citoyen, int place, int capacite, String contrainte) throws SQLException {
        try (var connexion = postgres.createConnection("");
             var requete = connexion.prepareStatement("""
                     INSERT INTO rendez_vous (id, citoyen_id, creneau_id, numero_place, capacite_creneau, statut, reserve_le)
                     VALUES (gen_random_uuid(), ?, ?, ?, ?, 'RESERVE', now())
                     """)) {
            requete.setObject(1, citoyen);
            requete.setObject(2, DEUX_PLACES);
            requete.setInt(3, place);
            requete.setInt(4, capacite);
            var echec = assertThrows(org.postgresql.util.PSQLException.class, requete::executeUpdate);
            assertEquals(contrainte, echec.getServerErrorMessage().getConstraint());
        }
    }

    @Test
    void annexeArchiveeConserveLesRendezVousMaisRefuseLesNouveaux() throws SQLException {
        UUID ancien = reserver(AMAL, DEUX_PLACES);
        executer("UPDATE annexe SET active=false WHERE code='TEST'");
        try {
            refuser(BILAL, DEUX_PLACES, Motif.CRENEAU_INCONNU);
            sessions.inTransaction(em -> assertNotNull(em.find(RendezVous.class, ancien)));
        } finally {
            executer("UPDATE annexe SET active=true WHERE code='TEST'");
        }
    }

    private UUID reserver(UUID citoyen, UUID creneau) {
        // Une session et une transaction indépendantes par appel, comme deux clients du service.
        return sessions.fromTransaction(em -> {
            var service = new ReservationService();
            service.em = em;
            service.correlation = new Correlation();
            service.correlation.reprendre("guichet-06");
            return service.reserver(citoyen, creneau);
        });
    }

    private void refuser(UUID citoyen, UUID creneau, Motif motif) {
        var refus = assertThrows(ReservationRefusee.class, () -> reserver(citoyen, creneau));
        assertEquals(motif, refus.getMotif());
        assertFalse(refus.getMessage().isBlank());
    }

    private Optional<UUID> tenter(UUID citoyen) {
        try {
            return Optional.of(reserver(citoyen, UNE_PLACE));
        } catch (ReservationRefusee refus) {
            assertEquals(Motif.CRENEAU_COMPLET, refus.getMotif());
            assertTrue(refus.getMessage().contains("complet"));
            return Optional.empty();
        }
    }

    @Test
    void deuxInstructeursPourUnDossier() throws Exception {
        try (var pool = Executors.newFixedThreadPool(2);
             var verrou = postgres.createConnection("");
             var stmt = verrou.createStatement()) {
            verrou.setAutoCommit(false);
            stmt.execute("select id from demande where numero='MC-1' for update");
            var a = pool.submit(() -> prendre("sara"));
            var b = pool.submit(() -> prendre("yassine"));
            attendreDeuxTransactionsBloquees("demande");
            verrou.commit();
            assertNotEquals(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS));
            try (var lignes = stmt.executeQuery("""
                    select d.statut,d.version,u.sub_keycloak from demande d join affectation f
                    on f.demande_id=d.id join agent u on u.id=f.instructeur_id where f.fin is null
                    """)) {
                assertTrue(lignes.next());
                assertEquals("EN_INSTRUCTION", lignes.getString(1));
                assertEquals(1, lignes.getLong(2));
                assertEquals(a.get() ? "sara" : "yassine", lignes.getString(3));
                assertFalse(lignes.next());
            }
        }
    }

    private boolean prendre(String sub) {
        try {
            sessions.inTransaction(em -> InstructionTestSupport.agent(em, sub).prendre("MC-1"));
            return true;
        } catch (InstructionService.Refus refus) {
            assertEquals(409, refus.statut);
            assertEquals("pris", refus.getMessage());
            return false;
        }
    }

    private void attendreDeuxTransactionsBloquees(String table) throws Exception {
        try (var observateur = postgres.createConnection("");
             var requete = observateur.createStatement()) {
            long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            while (System.nanoTime() < limite) {
                try (var lignes = requete.executeQuery("""
                        SELECT count(*) FROM pg_stat_activity
                        WHERE datname = current_database() AND wait_event_type = 'Lock'
                        AND query ILIKE '%%%s%%'
                        """.formatted(table))) {
                    lignes.next();
                    if (lignes.getInt(1) == 2) {
                        return;
                    }
                }
                Thread.sleep(20);
            }
            fail("Les deux transactions n'ont pas attendu le verrou sur " + table);
        }
    }

    private void executer(String sql) throws SQLException {
        try (var connexion = postgres.createConnection("");
             var requete = connexion.createStatement()) {
            requete.executeUpdate(sql);
        }
    }
}
