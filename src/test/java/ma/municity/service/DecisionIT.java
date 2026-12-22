package ma.municity.service;

import jakarta.ejb.SessionContext;
import ma.municity.config.Correlation;
import org.flywaydb.core.Flyway;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.*;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class DecisionIT {
    private final PostgreSQLContainer pg = new PostgreSQLContainer("postgres:16-alpine");
    private SessionFactory sessions;
    private Session em;
    private DecisionService chef, sara;
    private ControleFiscal taxes;
    private static final String IP="127.0.0.1";

    @BeforeAll void demarrer() {
        pg.start();
        Flyway.configure().dataSource(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword())
                .locations("classpath:db/migration","classpath:fixtures","classpath:instruction").load().migrate();
        sessions = new Configuration().setProperty("hibernate.connection.url",pg.getJdbcUrl())
                .setProperty("hibernate.connection.username",pg.getUsername())
                .setProperty("hibernate.connection.password",pg.getPassword()).buildSessionFactory();
    }

    private DecisionService agent(String sujet,String role) {
        var s = new DecisionService();
        s.em=em;
        s.fiscal=taxes;
        s.correlation=new Correlation();
        s.contexte=mock(SessionContext.class);
        when(s.contexte.getCallerPrincipal()).thenReturn(()->sujet);
        when(s.contexte.isCallerInRole(role)).thenReturn(true);
        return s;
    }

    private void sql(String texte) { em.createNativeMutationQuery(texte).executeUpdate(); }
    private Object lire(String texte) { return em.createNativeQuery(texte,Object.class).getSingleResult(); }

    @BeforeEach void initialiser() {
        em=sessions.openSession();
        em.beginTransaction();
        taxes=mock(ControleFiscal.class);
        chef=agent("chef","RESPONSABLE_SERVICE");
        sara=agent("sara","INSTRUCTEUR");
        sql("insert into agent(sub_keycloak,service_id,annexe_id,nom) select 'chef',service_id,annexe_id,'Chef' from agent where sub_keycloak='sara'");
        sql("update demarche set commerciale=false");
        sql("update demande set statut='EN_INSTRUCTION',responsable_id=(select id from agent where sub_keycloak='chef')");
        sql("insert into proposition(demande_id,auteur_id,choix,motif) select d.id,a.id,'ACCORD','Conforme' from demande d cross join agent a where a.sub_keycloak='sara'");
    }

    @AfterEach void retour() { em.getTransaction().rollback(); em.close(); }
    @AfterAll void arret() { if (sessions!=null) sessions.close(); pg.stop(); }

    @Test void refusMotiveEtConfidentialite() {
        assertEquals(400,chef.signer("MC-1","REFUS","  ",IP).statut());
        assertEquals(403,sara.signer("MC-1","ACCORD","",IP).statut());
        assertTrue(sara.dossiers().isEmpty());
        assertEquals(1,chef.dossiers().size());
        assertEquals(200,chef.signer("MC-1","REFUS","Justificatif expiré",IP).statut());
        assertEquals(409,chef.signer("MC-1","ACCORD","",IP).statut());
        assertEquals("REFUSEE",lire("select statut from demande"));
        assertEquals("REJECTED",lire("select contenu_json->>'outcome' from evenement_sortant"));
        assertFalse(lire("select cast(contenu_json as text) from evenement_sortant").toString().contains("Justificatif"));
        assertEquals("Justificatif expiré",agent("test-a","CITOYEN").dossiers().getFirst().motif());
        assertTrue(agent("test-b","CITOYEN").dossiers().isEmpty());
        verifyNoInteractions(taxes);
    }

    @Test void complementPuisReprise() {
        assertEquals(400,chef.signer("MC-1","COMPLEMENT","",IP).statut());
        assertEquals(200,chef.signer("MC-1","COMPLEMENT","Ajouter le plan",IP).statut());
        assertEquals("EN_ATTENTE_COMPLEMENT",lire("select statut from demande"));
        assertEquals(409,chef.signer("MC-1","ACCORD","",IP).statut());
        sql("update demande set statut='EN_INSTRUCTION'");
        assertEquals(200,chef.signer("MC-1","ACCORD","",IP).statut());
        assertEquals(2L,lire("select count(distinct contenu_json->>'decisionId') from evenement_sortant"));
        assertEquals(2L,lire("select count(distinct id) from evenement_sortant"));
    }

    @Test void panneBlocagePuisRegularisation() {
        sql("update demarche set commerciale=null");
        assertEquals("classification",chef.signer("MC-1","ACCORD",null,IP).cle());
        sql("update demarche set commerciale=true");
        when(taxes.verifier(any(),anyString())).thenReturn(ControleFiscal.Etat.INDISPONIBLE,
                ControleFiscal.Etat.BLOQUE,ControleFiscal.Etat.AUTORISE);
        assertEquals(503,chef.signer("MC-1","ACCORD",null,IP).statut());
        assertTrue(chef.dossiers().getFirst().attente());
        assertEquals("bloque",chef.signer("MC-1","ACCORD",null,IP).cle());
        assertEquals(0L,lire("select count(*) from decision"));
        assertEquals(0L,lire("select count(*) from evenement_sortant"));
        assertEquals(200,chef.signer("MC-1","ACCORD",null,IP).statut());
        assertEquals("ACCORDEE",lire("select statut from demande"));
        assertEquals("APPROVED",lire("select contenu_json->>'outcome' from evenement_sortant"));
    }

    private UUID deleguer(int jours) {
        assertEquals(200,chef.inviter("sara",jours,IP).statut());
        UUID id=sara.mandats().getFirst().id();
        assertTrue(sara.dossiers().isEmpty());
        assertEquals(200,sara.accepter(id,IP).statut());
        assertFalse(sara.mandats().getFirst().offre());
        assertEquals(1,sara.dossiers().size());
        assertEquals(true,lire("select fin_exclusive=debut+interval '"+jours+" days' from delegation where revoquee_le is null"));
        return id;
    }

    @Test void bornesEtRevocation() {
        for (int jours:new int[]{0,31}) assertEquals(400,chef.inviter("sara",jours,IP).statut());
        UUID id=deleguer(1);
        assertEquals(403,sara.revoquer(id,IP).statut());
        assertEquals(200,chef.revoquer(id,IP).statut());
        assertEquals(403,sara.signer("MC-1","ACCORD","",IP).statut());
        UUID autre=deleguer(30);
        assertEquals(200,sara.signer("MC-1","ACCORD","",IP).statut());
        assertEquals(autre,lire("select delegation_id from decision"));
        assertEquals("sara",lire("select a.sub_keycloak from decision x join agent a on a.id=x.signataire_id"));
        assertEquals(2L,lire("select count(*) from journal_audit where action='ATTRIBUTION' and resultat='active'"));
    }

    @Test void dossierSansTitulaireHorsMandat() {
        deleguer(1);
        sql("update demande set responsable_id=null");
        assertTrue(chef.dossiers().getFirst().libre());
        assertTrue(sara.dossiers().isEmpty());
        assertEquals(403,sara.rattacher("MC-1",IP).statut());
        assertEquals(200,chef.rattacher("MC-1",IP).statut());
        assertEquals(403,chef.rattacher("MC-1",IP).statut());
        assertEquals(1,sara.dossiers().size());
        assertEquals(200,sara.signer("MC-1","ACCORD",null,IP).statut());
    }

    @Test void expirationPendantControle() {
        deleguer(1);
        sql("update demarche set commerciale=true");
        when(taxes.verifier(any(),anyString())).thenAnswer(invocation -> {
            sql("update delegation set debut=now()-interval '1 day',fin_exclusive=now()");
            return ControleFiscal.Etat.AUTORISE;
        });
        assertEquals(403,sara.signer("MC-1","ACCORD","",IP).statut());
        assertEquals(0L,lire("select count(*) from decision"));
        assertTrue(sara.dossiers().isEmpty());
        assertEquals(403,sara.signer("MC-1","ACCORD","",IP).statut());
        var minuteur=new ExpirationDelegations();
        minuteur.em=em;
        minuteur.tracer();
        minuteur.tracer();
        assertEquals(1L,lire("select count(*) from journal_audit where action='EXPIRATION_DELEGATION'"));
        assertEquals(2L,lire("select count(*) from journal_audit where action='SIGNATURE' and resultat='interdit'"));
    }

    @Test void mauvaisServiceEtMauvaisDestinataire() {
        sql("update agent set service_id=(select id from service where code='URB') where sub_keycloak='yassine'");
        assertEquals(409,chef.inviter("yassine",1,IP).statut());
        assertEquals(403,sara.inviter("chef",1,IP).statut());
        assertEquals(200,chef.inviter("sara",1,IP).statut());
        UUID id=chef.mandats().getFirst().id();
        assertEquals(403,agent("yassine","INSTRUCTEUR").accepter(id,IP).statut());
        assertEquals(200,chef.revoquer(id,IP).statut());
        assertEquals(403,sara.accepter(id,IP).statut());
    }
}
