package ma.municity.service;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.persistence.OneToOne;
import ma.municity.model.*;
import org.flywaydb.core.Flyway;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.*;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.UUID;

import static ma.municity.service.InstructionTestSupport.agent;
import static org.junit.jupiter.api.Assertions.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RM06Test {
    private final PostgreSQLContainer pg = new PostgreSQLContainer("postgres:16-alpine");
    private SessionFactory sessions;
    private Session em;

    @BeforeAll
    void demarrer() {
        pg.start();
        Flyway.configure().dataSource(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword())
                .locations("classpath:db/migration","classpath:fixtures","classpath:instruction").load().migrate();
        var configuration = new Configuration().addAnnotatedClass(DossierInstruction.class)
                .addAnnotatedClass(Annexe.class).addAnnotatedClass(Citoyen.class)
                .addAnnotatedClass(Creneau.class).addAnnotatedClass(RendezVous.class);
        // Le profil A07 ajoute la relation Citoyen.foyer au modèle de réservation.
        for (var champ : Citoyen.class.getDeclaredFields()) {
            if (champ.isAnnotationPresent(OneToOne.class)) {
                configuration.addAnnotatedClass(champ.getType());
            }
        }
        sessions = configuration
                .setProperty("hibernate.connection.url",pg.getJdbcUrl())
                .setProperty("hibernate.connection.username",pg.getUsername())
                .setProperty("hibernate.connection.password",pg.getPassword())
                .buildSessionFactory();
    }

    @BeforeEach void ouvrir() {
        em = sessions.openSession();
        em.beginTransaction();
    }
    @AfterEach void annuler() {
        em.getTransaction().rollback();
        em.close();
    }
    @AfterAll void fermer() {
        if (sessions!=null) sessions.close();
        pg.stop();
    }

    private void sql(String texte) {
        em.createNativeMutationQuery(texte).executeUpdate();
    }

    private Object lire(String texte) {
        return em.createNativeQuery(texte, Object.class).getSingleResult();
    }

    private void limite(String requete, String message) {
        var erreur = assertThrows(org.hibernate.exception.ConstraintViolationException.class, () -> sql(requete));
        assertEquals("23514",erreur.getSQLState());
        assertTrue(erreur.getSQLException().getMessage().contains(message));
    }

    private void cinqDemandes() {
        sql("""
                insert into demande(numero,citoyen_id,annexe_id,demarche_id,statut,frais_mad)
                select 'D-'||n,citoyen_id,annexe_id,demarche_id,'SOUS_RESERVE',0
                from demande cross join generate_series(1,4) n
                """);
    }

    @Test void cinqPuisRefusSixieme() {
        cinqDemandes();
        limite("""
                insert into demande(numero,citoyen_id,annexe_id,demarche_id,statut,frais_mad)
                select 'SIX',citoyen_id,annexe_id,demarche_id,'DEPOSEE',0 from demande where numero='MC-1'
                ""","5 demandes");
    }

    @Test void reouvertureRecomptee() {
        cinqDemandes();
        sql("update demande set statut='REFUSEE' where numero='MC-1'");
        sql("update demande set statut='EN_COURS' where numero='MC-1'");
        sql("""
                insert into demande(numero,citoyen_id,annexe_id,demarche_id,statut,frais_mad)
                select 'SIX',citoyen_id,annexe_id,demarche_id,'REFUSEE',0 from demande where numero='MC-1'
                """);
        limite("update demande set statut='EN_COURS' where numero='SIX'","5 demandes");
    }

    @Test void quarantePuisRefusEtReouverture() {
        sql("""
                insert into citoyen(id,sub_keycloak,nom,prenom,email)
                select gen_random_uuid(),'c-'||n,'Test','Test','c'||n||'@example.test' from generate_series(1,40) n
                """);
        sql("""
                insert into demande(numero,citoyen_id,annexe_id,demarche_id,statut,frais_mad)
                select u.sub_keycloak,u.id,d.annexe_id,d.demarche_id,'DEPOSEE',0
                from citoyen u cross join demande d where u.sub_keycloak like 'c-%'
                """);
        sql("""
                insert into affectation(demande_id,instructeur_id,debut)
                select d.id,a.id,now() from demande d cross join agent a
                where a.sub_keycloak='sara' and d.numero not in ('MC-1','c-40')
                """);
        var sara = agent(em,"sara");
        sara.prendre("c-40");
        em.flush();
        assertEquals("quota",assertThrows(InstructionService.Refus.class,()->sara.prendre("MC-1")).getMessage());
        sql("update demande set statut='REFUSEE' where numero='c-1'");
        sara.prendre("MC-1");
        em.flush();
        limite("update demande set statut='DEPOSEE' where numero='c-1'","40 dossiers");
    }

    private UUID reserver(int n) {
        var service = new ReservationService();
        service.em = em;
        // Hors conteneur CDI, chaque réservation doit avoir son propre contexte de corrélation (A06).
        for (var champ : ReservationService.class.getDeclaredFields()) {
            if (champ.isAnnotationPresent(Inject.class) && champ.getType().isAnnotationPresent(RequestScoped.class)) {
                try {
                    champ.set(service, champ.getType().getConstructor().newInstance());
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError("Initialisation impossible de " + champ.getName(), e);
                }
            }
        }
        return service.reserver(UUID.fromString("20000000-0000-0000-0000-000000000001"),
                UUID.fromString("30000000-0000-0000-0000-00000000000"+n));
    }

    @Test void deuxFutursPuisAnnulation() {
        sql("""
                insert into creneau(id,annexe_id,debut,fin,capacite)
                select '30000000-0000-0000-0000-000000000004',id,now()+interval '3 days', now()+interval '4 days',1
                from annexe where code='TEST'
                """);
        reserver(1);
        em.flush();
        reserver(2);
        em.flush();
        sql("update rendez_vous set statut='CONFIRME'");
        assertEquals(ReservationRefusee.Motif.QUOTA_ATTEINT,
                assertThrows(ReservationRefusee.class,()->reserver(4)).getMotif());
        sql("update rendez_vous set statut='ANNULE' where creneau_id::text like '%001'");
        assertNotNull(reserver(4));
        em.flush();
    }

    private UUID passe(String intervalle) {
        UUID id = UUID.randomUUID();
        sql("""
                with c as (insert into creneau(id,annexe_id,debut,fin,capacite)
                  select gen_random_uuid(),id,now()-interval '%s'-interval '30 minutes',now()-interval '%s',1
                  from annexe where code='TEST' returning id)
                insert into rendez_vous(id,citoyen_id,creneau_id,numero_place,capacite_creneau,statut,reserve_le)
                select '%s',u.id,c.id,1,1,'CONFIRME',now()-interval '1 year' from citoyen u cross join c
                where u.sub_keycloak='test-a'
                """.formatted(intervalle,intervalle,id));
        return id;
    }

    @Test void sixMoisInclusEtTroisAbsencesAutorisees() {
        sql("set local time zone 'Africa/Casablanca'");
        var g = agent(em,"guichet");
        g.absence(passe("6 months"));
        g.absence(passe("3 months"));
        g.absence(passe("1 month"));
        assertNotNull(reserver(1));
        em.flush();
        g.absence(passe("0 days"));
        assertEquals(ReservationRefusee.Motif.SUSPENSION,
                assertThrows(ReservationRefusee.class,()->reserver(2)).getMotif());
    }

    @Test void quatreAbsencesEtExpirationExacte() {
        sql("set local time zone 'Africa/Casablanca'");
        var g = agent(em,"guichet");
        g.absence(passe("8 months"));
        g.absence(passe("5 months"));
        g.absence(passe("2 months"));
        g.absence(passe("1 month"));
        assertNotNull(reserver(1));
        em.flush();
        var id = passe("1 day");
        g.absence(id);
        assertEquals(409,assertThrows(InstructionService.Refus.class,()->g.absence(id)).statut);
        assertEquals(ReservationRefusee.Motif.SUSPENSION,
                assertThrows(ReservationRefusee.class,()->reserver(2)).getMotif());
        String base = "select suspension_en_ligne(id,now()-interval '1 day'+interval '3 months'";
        String fin = ") from citoyen where sub_keycloak='test-a'";
        assertEquals(true,lire(base+"-interval '1 second'"+fin));
        assertEquals(false,lire(base+fin));
    }

    @Test void accesEtCircuitSansDecisionFinale() {
        var sara = agent(em,"sara");
        assertThrows(InstructionService.Refus.class,()->agent(em,"guichet").prendre("MC-1"));
        assertThrows(InstructionService.Refus.class,()->agent(em,"inconnu").prendre("MC-1"));
        sara.prendre("MC-1");
        em.flush();
        var autre = agent(em,"yassine");
        assertEquals(403,assertThrows(InstructionService.Refus.class,()->autre.avis("MC-1","URB","Avis")).statut);
        assertThrows(InstructionService.Refus.class,()->sara.avis("MC-1","INCONNU","Avis"));
        sara.avis("MC-1","URB","Conforme");
        assertThrows(InstructionService.Refus.class,()->sara.proposer("MC-1","REFUS"," "));
        assertThrows(InstructionService.Refus.class,()->sara.proposer("MC-1","AUTRE","Motif"));
        sara.proposer("MC-1","ACCORD","Pièces conformes");
        assertEquals("termine",assertThrows(InstructionService.Refus.class,
                ()->sara.proposer("MC-1","REFUS","Doublon")).getMessage());
        assertEquals("EN_INSTRUCTION",lire("select statut from demande"));
        assertEquals("ACCORD",lire("select choix from proposition"));
        assertEquals("Conforme",lire("select contenu from avis_service"));
        assertEquals(1,sara.mesDossiers().size());
        assertTrue(autre.mesDossiers().isEmpty());
    }
}
