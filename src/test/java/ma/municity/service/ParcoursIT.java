package ma.municity.service;

import com.google.zxing.*;
import com.google.zxing.common.HybridBinarizer;
import jakarta.ejb.SessionContext;
import jakarta.json.Json;
import jakarta.transaction.TransactionSynchronizationRegistry;
import ma.municity.config.Correlation;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.flywaydb.core.Flyway;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ParcoursIT {
    private final PostgreSQLContainer pg=new PostgreSQLContainer("postgres:16-alpine");
    private SessionFactory sessions;
    private Session em;
    private ParcoursService guichet,amal,bilal;
    private static final String IP="127.0.0.1";
    @TempDir Path dossier;

    @BeforeAll void demarrer() {
        pg.start();
        Flyway.configure().dataSource(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword())
                .locations("classpath:db/migration","classpath:fixtures","classpath:instruction").load().migrate();
        sessions=new Configuration().setProperty("hibernate.connection.url",pg.getJdbcUrl())
                .setProperty("hibernate.connection.username",pg.getUsername())
                .setProperty("hibernate.connection.password",pg.getPassword()).buildSessionFactory();
    }

    private ParcoursService service(Session session,String sujet,String role) {
        var s=new ParcoursService();
        s.em=session;
        s.contexte=mock(SessionContext.class);
        when(s.contexte.getCallerPrincipal()).thenReturn(()->sujet);
        when(s.contexte.isCallerInRole(role)).thenReturn(true);
        s.stockage=new StockagePieces(dossier);
        s.stockage.transactions=mock(TransactionSynchronizationRegistry.class);
        s.correlation=new Correlation();
        s.base="https://exemple.test/municity";
        return s;
    }

    private void sql(String texte) { em.createNativeMutationQuery(texte).executeUpdate(); }
    private Object lire(String texte) { return em.createNativeQuery(texte,Object.class).getSingleResult(); }

    @BeforeEach void ouvrir() {
        em=sessions.openSession();
        em.beginTransaction();
        guichet=service(em,"guichet","AGENT_GUICHET");
        amal=service(em,"test-a","CITOYEN");
        bilal=service(em,"test-b","CITOYEN");
    }

    @AfterEach void retour() {
        if (em.getTransaction().isActive()) em.getTransaction().rollback();
        em.close();
    }
    @AfterAll void arret() { if (sessions!=null) sessions.close(); pg.stop(); }

    @Test void synchronisationPersonnelleEtConservationEnCasDePanne() throws Exception {
        var p=new PaiementsService();
        p.em=em;
        p.contexte=amal.contexte;
        p.correlation=new Correlation();
        p.client=mock(ClientPasserelle.class);
        String id=lire("select id from citoyen where sub_keycloak='test-a'").toString();
        var paye=Json.createObjectBuilder().add("paymentId","pay-sync").add("referenceId","avis-sync")
                .add("citizenId",id).add("amount",200).add("currency","MAD").add("method","CARD_SIMULATED")
                .add("status","PAID").add("receiptNumber","QUIT-42").add("paidAt","2026-12-25T12:00:00Z").build();
        var tiers=Json.createObjectBuilder(paye).add("citizenId",UUID.randomUUID().toString()).build();
        var rembourse=Json.createObjectBuilder(paye).add("status","REFUNDED").build();
        var donnees=Json.createArrayBuilder().add(paye).build();
        when(p.client.consulter(eq("payments?citizenId="+id),anyString()))
                .thenReturn(donnees,donnees,Json.createArrayBuilder().add(tiers).build())
                .thenThrow(new java.io.IOException())
                .thenReturn(Json.createArrayBuilder().add(rembourse).build());
        assertTrue(p.actualiser(IP));
        assertTrue(p.actualiser(IP));
        assertFalse(p.actualiser(IP));
        assertFalse(p.actualiser(IP));
        assertEquals(1L,lire("select count(*) from historique_paiement"));
        assertEquals("QUIT-42",lire("select quittance from historique_paiement"));
        assertTrue(p.actualiser(IP));
        assertEquals("REFUNDED",lire("select statut from historique_paiement"));
        assertNull(lire("select quittance from historique_paiement"));
    }

    private void accord() {
        sql("update demande set statut='ACCORDEE'");
        sql("""
                insert into decision(id,demande_id,signataire_id,nature,signee_le)
                select gen_random_uuid(),d.id,a.id,'ACCORD',clock_timestamp()
                from demande d cross join agent a where a.sub_keycloak='sara'
                """);
    }

    @Test void documentEtQrReel() throws Exception {
        accord();
        assertEquals(1,guichet.guichet(IP).size());
        UUID id=guichet.delivrer("MC-1",IP);
        assertEquals(id,guichet.delivrer("MC-1",IP));
        assertEquals(1L,lire("select count(*) from document_delivre"));
        var fichier=amal.telecharger(id,IP);
        assertArrayEquals(fichier.contenu(),guichet.telecharger(id,IP).contenu());
        try (var pdf=Loader.loadPDF(fichier.contenu())) {
            String texte=new PDFTextStripper().getText(pdf);
            assertTrue(texte.contains("Amal Test"));
            assertTrue(texte.contains(fichier.numero()));
            var image=new PDFRenderer(pdf).renderImageWithDPI(0,144);
            int w=image.getWidth(), h=image.getHeight();
            var pixels=new RGBLuminanceSource(w,h,image.getRGB(0,0,w,h,null,0,w));
            String lien=new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(pixels))).getText();
            assertTrue(lien.matches("https://exemple.test/municity/verifier[?]code=[0-9a-f-]{36}"));
            var verif=amal.verifier(UUID.fromString(lien.substring(lien.indexOf('=')+1)),IP);
            assertEquals(fichier.numero(),verif.numero());
            assertFalse(verif.toString().contains("Amal"));
        }
        assertNull(amal.verifier(id,IP));
        assertNull(bilal.telecharger(id,IP));
        assertTrue(bilal.historique(IP).isEmpty());
        assertEquals(id,amal.historique(IP).getFirst().document());
        assertEquals(1L,lire("select count(*) from journal_audit where resultat='REFUS' and action='TELECHARGER'"));
    }

    @Test void aucunDocumentSansAccordOuHorsAnnexe() {
        assertNull(guichet.delivrer("MC-1",IP));
        accord();
        sql("insert into annexe(id,code,nom,rue,ville,code_postal) values(gen_random_uuid(),'NORD','Nord','Rue B','Meknès','50000')");
        sql("update agent set annexe_id=(select id from annexe where code='NORD') where sub_keycloak='guichet'");
        assertTrue(guichet.guichet(IP).isEmpty());
        assertNull(guichet.delivrer("MC-1",IP));
        assertNull(amal.delivrer("MC-1",IP));
        assertEquals(0L,lire("select count(*) from document_delivre"));
    }

    @Test void doubleDelivrance() throws Exception {
        accord();
        em.getTransaction().commit();
        try (var pool=Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<UUID> creer=()->sessions.fromTransaction(s ->
                    service(s,"guichet","AGENT_GUICHET").delivrer("MC-1",IP));
            var premier=pool.submit(creer);
            var second=pool.submit(creer);
            assertEquals(premier.get(20,TimeUnit.SECONDS),second.get(20,TimeUnit.SECONDS));
        } finally {
            sessions.inTransaction(s -> {
                s.createNativeMutationQuery("delete from document_delivre").executeUpdate();
                s.createNativeMutationQuery("delete from decision").executeUpdate();
                s.createNativeMutationQuery("update demande set statut='DEPOSEE'").executeUpdate();
            });
        }
    }

    @Test void ordreEtActualisationSansDebit() {
        sql("update demande set depose_le=now()-interval '3 days'");
        sql("""
                insert into rendez_vous(id,citoyen_id,creneau_id,numero_place,capacite_creneau,statut,reserve_le)
                select gen_random_uuid(),d.citoyen_id,c.id,1,c.capacite,'RESERVE',now()-interval '1 day'
                from demande d cross join creneau c limit 1
                """);
        var p=new PaiementsService();
        p.em=em;
        p.contexte=mock(SessionContext.class);
        when(p.contexte.getCallerPrincipal()).thenReturn(()->"payment-service-client");
        p.correlation=new Correlation();
        sql("update demande set frais_mad=123.45");
        var montant=p.montant("MC-1",IP);
        assertEquals("123.45",montant.getJsonNumber("amount").toString());
        assertNull(p.montant("INCONNU",IP));
        var attente=Json.createObjectBuilder(montant).add("paymentId","pay-1").add("method","CASH")
                .add("status","EN_ATTENTE_REGISTRE_NATIONAL").addNull("paidAt").addNull("receiptNumber").build();
        assertEquals(204,p.recevoir("pay-1",attente,IP));
        assertEquals("EN_ATTENTE_REGISTRE_NATIONAL",amal.historique(IP).getFirst().etat());
        var paye=Json.createObjectBuilder(attente).add("status","PAID").add("receiptNumber","QUIT-01")
                .add("paidAt",java.time.OffsetDateTime.now().toString()).build();
        assertEquals(204,p.recevoir("pay-1",paye,IP));
        assertEquals(204,p.recevoir("pay-1",paye,IP));
        assertEquals(409,p.recevoir("pay-1",attente,IP));
        assertEquals(400,p.recevoir("pay-2",paye,IP));
        var tiers=Json.createObjectBuilder(paye).add("citizenId","20000000-0000-0000-0000-000000000002").build();
        assertEquals(409,p.recevoir("pay-1",tiers,IP));
        var lignes=amal.historique(IP);
        assertEquals(lignes,amal.historique(IP));
        assertEquals("QUIT-01",lignes.getFirst().quittance());
        assertEquals(java.util.List.of("paiement","rdv","demande"),lignes.stream().map(ParcoursService.Ligne::categorie).toList());
        assertTrue(bilal.historique(IP).isEmpty());
        assertEquals(1L,lire("select count(*) from historique_paiement"));
    }
}
