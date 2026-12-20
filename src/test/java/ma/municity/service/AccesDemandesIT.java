package ma.municity.service;

import jakarta.ejb.EJBAccessException;
import jakarta.ejb.SessionContext;
import jakarta.interceptor.InvocationContext;
import ma.municity.dto.ApercuDemande;
import org.flywaydb.core.Flyway;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.*;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AccesDemandesIT {
    private static final String SUB = "20000000-0000-0000-0000-00000000000";
    private final PostgreSQLContainer db = new PostgreSQLContainer("postgres:16-alpine");
    private SessionFactory sessions;

    @BeforeAll
    void demarrer() {
        db.start();
        Flyway.configure().dataSource(db.getJdbcUrl(), db.getUsername(), db.getPassword())
                .locations("classpath:db/migration", "classpath:acces").load().migrate();
        sessions = new Configuration()
                .setProperty("hibernate.connection.url", db.getJdbcUrl())
                .setProperty("hibernate.connection.username", db.getUsername())
                .setProperty("hibernate.connection.password", db.getPassword()).buildSessionFactory();
    }

    @AfterAll
    void arreter() {
        if (sessions != null) sessions.close();
        db.stop();
    }

    private AccesDemandes service(int sujet, String role) {
        var service = new AccesDemandes();
        service.contexte = mock(SessionContext.class);
        when(service.contexte.getCallerPrincipal()).thenReturn(() -> SUB + sujet);
        when(service.contexte.isCallerInRole(role)).thenReturn(true);
        return service;
    }

    @Test
    void citoyenNeVoitQueSonDossier() {
        sessions.inTransaction(em -> {
            var acces = service(1, "CITOYEN");
            acces.em = em;
            assertEquals(1, acces.liste().size());
            assertEquals("MC-1001", acces.liste().getFirst().numero());
            assertNull(acces.consulter("MC-1002"));
            assertNull(acces.consulter(""));
            assertNull(acces.consulter("' or 1=1"));
            assertNull(acces.consulter("inconnu"));
            assertNotNull(acces.consulter("MC-1001"));
        });
    }

    @Test
    void affectationOuDelegationValideDansLeService() {
        sessions.inTransaction(em -> {
            var acces = service(3, "INSTRUCTEUR");
            acces.em = em;
            assertNotNull(acces.consulter("MC-1001"));
            assertNull(acces.consulter("MC-1002"));
            em.createNativeQuery("""
                    insert into delegation(responsable_id, instructeur_id, service_id, debut, fin_exclusive)
                    select r.id, i.id, i.service_id, current_timestamp-interval '1 day', current_timestamp
                    from agent i cross join agent r where i.sub_keycloak=?1 and r.sub_keycloak=?2
                    """).setParameter(1, SUB + 3).setParameter(2, SUB + 6).executeUpdate();
            assertNull(acces.consulter("MC-1002"), "Fin exclusive");
            em.createNativeQuery("update delegation set fin_exclusive=current_timestamp+interval '1 day'").executeUpdate();
            assertNotNull(acces.consulter("MC-1002"));
            em.createNativeQuery("update delegation set revoquee_le=current_timestamp").executeUpdate();
            assertNull(acces.consulter("MC-1002"));
            em.createNativeQuery("update agent set actif=false where sub_keycloak=?1").setParameter(1, SUB + 3).executeUpdate();
            assertNull(acces.consulter("MC-1001"));
            em.createNativeQuery("update agent set actif=true where sub_keycloak=?1").setParameter(1, SUB + 3).executeUpdate();
        });
    }

    @Test
    void projectionFinanciereEtAccesParRole() {
        sessions.inTransaction(em -> {
            var regie = service(4, "REGISSEUR");
            regie.em = em;
            ApercuDemande d = regie.consulter("MC-1002");
            assertEquals("12.50", d.frais().toPlainString());
            assertNull(d.demarche());
            assertNull(d.statut());
            var responsable = service(6, "RESPONSABLE_SERVICE");
            responsable.em = em;
            assertEquals(2, responsable.liste().size());
            var autre = service(4, "RESPONSABLE_SERVICE");
            autre.em = em;
            assertTrue(autre.liste().isEmpty());
            var admin = service(1, "ADMIN");
            admin.em = em;
            assertTrue(admin.liste().isEmpty());
        });
    }

    @Test
    void reservationVerifieIdentiteAvantTouteEcriture() throws Exception {
        var appel = mock(InvocationContext.class);
        when(appel.getMethod()).thenReturn(ReservationService.class.getMethod("reserver", UUID.class, UUID.class));
        var controle = new ProprieteReservation();
        controle.contexte = service(1, "CITOYEN").contexte;
        try (var em = sessions.openSession()) {
            controle.em = em;
            when(appel.getParameters()).thenReturn(new Object[]{UUID.fromString(SUB + 2), UUID.randomUUID()});
            assertThrows(EJBAccessException.class, () -> controle.verifier(appel));
            verify(appel, never()).proceed();
            when(appel.getParameters()).thenReturn(new Object[]{UUID.fromString(SUB + 1), UUID.randomUUID()});
            controle.verifier(appel);
            verify(appel).proceed();
        }
    }
}
