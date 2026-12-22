package ma.municity.service;

import jakarta.ejb.SessionContext;
import jakarta.enterprise.inject.Instance;
import jakarta.json.JsonObject;
import jakarta.json.JsonValue;
import jakarta.security.enterprise.identitystore.openid.OpenIdContext;
import ma.municity.dto.CompteCitoyen;
import ma.municity.dto.ProfilCitoyen;
import ma.municity.model.Annexe;
import ma.municity.model.Citoyen;
import ma.municity.model.Creneau;
import ma.municity.model.Foyer;
import ma.municity.model.RendezVous;
import org.flywaydb.core.Flyway;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.UUID;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CompteCitoyenIT {

    private final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");
    private SessionFactory sessions;

    @BeforeAll
    void demarrer() {
        postgres.start();
        Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration", "classpath:fixtures").load().migrate();
        sessions = new Configuration()
                .addAnnotatedClass(Annexe.class).addAnnotatedClass(Citoyen.class)
                .addAnnotatedClass(Foyer.class).addAnnotatedClass(Creneau.class)
                .addAnnotatedClass(RendezVous.class)
                .setProperty("hibernate.connection.url", postgres.getJdbcUrl())
                .setProperty("hibernate.connection.username", postgres.getUsername())
                .setProperty("hibernate.connection.password", postgres.getPassword())
                .setProperty("hibernate.hbm2ddl.auto", "validate").buildSessionFactory();
    }

    @AfterAll
    void arreter() {
        if (sessions != null) {
            sessions.close();
        }
        postgres.stop();
    }

    private ProfilCitoyen profil(String cin, String mineurs) {
        return new ProfilCitoyen("  Salma ", "Test", cin, "3 rue du Parc", "Meknès", "50000", "1", mineurs);
    }

    @SuppressWarnings("unchecked")
    private CompteCitoyenService service(Session em, String sub) {
        var comptes = new CompteCitoyenService();
        comptes.em = em;
        comptes.session = mock(SessionContext.class);
        when(comptes.session.getCallerPrincipal()).thenReturn(() -> sub);
        comptes.identite = mock(Instance.class);
        var oidc = mock(OpenIdContext.class);
        when(comptes.identite.isResolvable()).thenReturn(true);
        when(comptes.identite.get()).thenReturn(oidc);
        when(oidc.getSubject()).thenReturn(sub);
        var claims = mock(JsonObject.class);
        when(oidc.getClaimsJson()).thenReturn(claims);
        when(claims.get("email_verified")).thenReturn(JsonValue.TRUE);
        when(claims.getString("email", "")).thenReturn("salma@example.test");
        return comptes;
    }

    private void agir(String sub, Consumer<CompteCitoyenService> action) {
        sessions.inTransaction(em -> action.accept(service(em, sub)));
    }

    private CompteCitoyen lire(String sub) {
        return sessions.fromTransaction(em -> service(em, sub).consulter());
    }

    @Test
    void profilIsoleEtModificationConcurrenteDuFoyer() {
        assertEquals(-1, lire("salma").version());
        agir("salma", s -> s.enregistrer(profil("ab123", "0"), -1));
        var compte = lire("salma");
        assertEquals("Salma", compte.profil().prenom());
        assertEquals("AB123", compte.profil().cin());
        assertEquals("Meknès", compte.profil().ville());
        assertNull(lire("tiers").profil());
        assertThrows(CompteRefuse.class, () -> agir("tiers", s -> s.archiver(compte.version())));
        agir("salma", s -> s.enregistrer(profil("AB123", "2"), compte.version()));
        assertThrows(CompteRefuse.class, () -> agir("salma", s -> s.enregistrer(profil("AB123", "1"), compte.version())));
        assertEquals("2", lire("salma").profil().mineurs());
        assertThrows(CompteRefuse.class, () -> agir("tiers", s -> s.enregistrer(profil("AB123", "1"), -1)));
        assertNull(lire("tiers").profil());
    }

    @Test
    void completerUnAncienComptePuisArchiverConserveLeRendezVous() {
        var ancien = lire("test-a");
        assertEquals("Amal", ancien.profil().prenom());
        assertTrue(ancien.profil().cin().isEmpty());
        agir("test-a", s -> s.enregistrer(profil("XY123", "0"), ancien.version()));
        var citoyen = UUID.fromString("20000000-0000-0000-0000-000000000001");
        var creneau = UUID.fromString("30000000-0000-0000-0000-000000000001");
        sessions.inTransaction(em -> em.createNativeMutationQuery("""
                INSERT INTO rendez_vous(id, citoyen_id, creneau_id, numero_place, capacite_creneau, statut, reserve_le)
                VALUES (gen_random_uuid(), ?1, ?2, 1, 1, 'RESERVE', now())
                """).setParameter(1, citoyen).setParameter(2, creneau).executeUpdate());
        long version = lire("test-a").version();
        agir("test-a", s -> s.archiver(version));
        assertTrue(lire("test-a").archive());
        assertNull(lire("test-a").profil());
        assertThrows(CompteRefuse.class, () -> agir("test-a", s -> s.enregistrer(profil("XY123", "1"), -1)));
        sessions.inTransaction(em -> {
            assertEquals(1L, em.createQuery("select count(r) from RendezVous r where r.citoyen.id = :id", Long.class)
                    .setParameter("id", citoyen).getSingleResult());
            assertEquals("XY123", em.find(Citoyen.class, citoyen).profil().cin());
        });
        var refus = assertThrows(ReservationRefusee.class, () -> sessions.inTransaction(em -> {
            var guichet = new ReservationService();
            guichet.em = em;
            guichet.reserver(citoyen, creneau);
        }));
        assertEquals(ReservationRefusee.Motif.CITOYEN_INCONNU, refus.getMotif());
    }

    @Test
    void saisieInvalideEtIdentiteNonVerifieeNeCreentRien() {
        var invalide = new ProfilCitoyen("", null, "X Y", "", "", "ABC", "0", "0");
        var refus = assertThrows(CompteRefuse.class, () -> agir("autre", s -> s.enregistrer(invalide, -1)));
        assertEquals(CompteRefuse.Motif.SAISIE, refus.motif());
        assertTrue(refus.erreurs().keySet().containsAll(java.util.List.of("cin", "prenom", "codePostal", "adultes")));
        assertFalse(profil("A1", "-1").erreurs().isEmpty());
        assertThrows(CompteRefuse.class, () -> agir("autre", s -> {
            when(s.identite.get().getSubject()).thenReturn("tiers");
            s.enregistrer(profil("AB222", "0"), -1);
        }));
        assertThrows(CompteRefuse.class, () -> agir("autre", s -> {
            when(s.identite.get().getClaimsJson().get("email_verified")).thenReturn(JsonValue.FALSE);
            s.enregistrer(profil("AB222", "0"), -1);
        }));
        assertNull(lire("autre").profil());
    }
}
