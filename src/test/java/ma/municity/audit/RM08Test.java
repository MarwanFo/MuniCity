package ma.municity.audit;

import jakarta.enterprise.inject.Instance;
import jakarta.interceptor.InvocationContext;
import ma.municity.dto.ApercuDemande;
import ma.municity.dto.Justificatifs;
import ma.municity.service.*;
import org.flywaydb.core.Flyway;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.*;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RM08Test {
    private final PostgreSQLContainer pg=new PostgreSQLContainer("postgres:16-alpine");
    private SessionFactory sessions;
    private ContexteAudit contexte;

    @BeforeAll void demarrer() throws Exception {
        pg.start();
        Flyway.configure().dataSource(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword())
                .locations("classpath:db/migration","classpath:fixtures","classpath:instruction").load().migrate();
        try (var c=pg.createConnection("");var s=c.createStatement()) {
            s.execute(Files.readString(Path.of("docs/core/audit-droits.sql")));
            s.execute("create role admin nologin");
            s.execute("grant municity_audit_app to admin");
        }
        sessions=new Configuration().setProperty("hibernate.connection.url",pg.getJdbcUrl())
                .setProperty("hibernate.connection.username",pg.getUsername())
                .setProperty("hibernate.connection.password",pg.getPassword()).buildSessionFactory();
    }

    @BeforeEach void ouvrir() {
        contexte=new ContexteAudit();
        contexte.ouvrir("sara","192.0.2.42",UUID.randomUUID().toString());
    }

    @AfterAll void fermer() {
        if (sessions!=null) sessions.close();
        pg.stop();
    }

    @Test void ajoutSeulEtHorlogeServeur() throws Exception {
        try (var c=pg.createConnection("");var s=c.createStatement()) {
            s.execute("set role admin");
            assertEquals(1,s.executeUpdate("""
                    insert into journal_audit(acteur_sub,action,type_entite,reference_entite,ip,resultat,correlation_id)
                    values ('admin','CONSULTATION','journal','audit','192.0.2.1','OK','test-admin')
                    """));
            try (var r=s.executeQuery("select noter_expirations()")) {
                assertTrue(r.next());
                assertEquals(0L,r.getLong(1));
            }
            for (String sql : List.of("select * from journal_audit","update journal_audit set action='EDIT'",
                    "delete from journal_audit","truncate journal_audit","alter table journal_audit disable trigger all",
                    "insert into journal_audit(horodatage) values (now())")) {
                assertEquals("42501",assertThrows(SQLException.class,()->s.execute(sql)).getSQLState(),sql);
            }
            try (var r=s.executeQuery("select * from page_audit(0,'admin','journal','audit',null,null,50)")) {
                assertTrue(r.next());
                assertNotNull(r.getTimestamp("horodatage"));
            }
            s.execute("reset role");
            for (String sql : List.of("update journal_audit set action='EDIT'","delete from journal_audit",
                    "truncate journal_audit")) {
                assertEquals("42501",assertThrows(SQLException.class,()->s.execute(sql)).getSQLState());
            }
        }
    }

    private EcritureAudit ecriture(org.hibernate.Session s) {
        var audit=new EcritureAudit();
        audit.em=s;
        audit.contexte=contexte;
        return audit;
    }

    @SuppressWarnings("unchecked")
    private IntercepteurAudit intercepteur(org.hibernate.Session s) {
        var i=new IntercepteurAudit();
        i.em=s;
        i.contexte=contexte;
        i.journal=mock(Instance.class);
        // Simuler la transaction REQUIRES_NEW de l'EJB dans une session indépendante.
        when(i.journal.get()).thenReturn(new EcritureAudit() {
            @Override public void tracer(String action,String type,java.util.Collection<String> refs,String etat) {
                sessions.inTransaction(tx -> ecriture(tx).tracer(action,type,refs,etat));
            }
        });
        return i;
    }

    private InvocationContext appel(Class<?> classe,String nom,Object param) throws Exception {
        var ctx=mock(InvocationContext.class);
        var methode=java.util.Arrays.stream(classe.getMethods()).filter(m->m.getName().equals(nom))
                .findFirst().orElseThrow();
        when(ctx.getMethod()).thenReturn(methode);
        when(ctx.getParameters()).thenReturn(new Object[]{param});
        return ctx;
    }

    private List<LectureAudit.Ligne> lire(String type,String ref) {
        return sessions.fromTransaction(s -> {
            var lecture=new LectureAudit();
            lecture.em=s;
            return lecture.page(new LectureAudit.Filtre("sara",type,ref,null,null),0,501).stream()
                    .filter(l -> l.correlation().equals(contexte.correlation())).toList();
        });
    }

    @Test void lecturesDossierPiecesEtDocuments() throws Exception {
        UUID piece=UUID.randomUUID(),doc=UUID.randomUUID();
        try (var s=sessions.openSession()) {
            var tx=s.beginTransaction();
            var i=intercepteur(s);
            var dossier=new ApercuDemande("MC-1","Acte","DEPOSEE",null);
            var consultation=appel(AccesDemandes.class,"consulter","MC-1");
            when(consultation.proceed()).thenReturn(dossier);
            assertSame(dossier,i.auditer(consultation));
            var pieces=appel(PieceService.class,"ouvrir","MC-1");
            when(pieces.proceed()).thenReturn(new Justificatifs.Dossier(dossier,List.of(),
                    List.of(new Justificatifs.Piece(piece,"confidentiel","image/png",10,null)),true));
            i.auditer(pieces);
            i.auditer(appel(PieceService.class,"telecharger",piece));
            var historique=appel(ParcoursService.class,"historique","192.0.2.42");
            when(historique.proceed()).thenReturn(List.of(new ParcoursService.Ligne("","document","N",
                    "confidentiel","DELIVRE",null,null,doc,null)));
            i.auditer(historique);
            tx.rollback();
        }
        assertEquals("CONSULTER",lire("demande","MC-1").getFirst().action());
        assertEquals(2,lire("piece",piece.toString()).size());
        assertEquals("HISTORIQUE",lire("document",doc.toString()).getFirst().action());
        for (var ligne:lire("","")) {
            assertEquals("192.0.2.42",ligne.ip());
            assertFalse(ligne.toString().contains("confidentiel"));
            assertNotNull(ligne.date());
        }
    }

    @Test void refusSurvitAuRollback() throws Exception {
        UUID id=UUID.randomUUID();
        try (var s=sessions.openSession()) {
            var tx=s.beginTransaction();
            var i=intercepteur(s);
            var ctx=appel(PieceService.class,"telecharger",id);
            when(ctx.proceed()).thenThrow(PieceRefusee.interdite());
            assertThrows(PieceRefusee.class,()->i.auditer(ctx));
            i.auditer(appel(AccesDemandes.class,"consulter","MC-TIERS"));
            tx.rollback();
        }
        assertEquals("REFUS",lire("piece",id.toString()).getFirst().resultat());
        assertEquals("REFUS",lire("demande","MC-TIERS").getFirst().resultat());
    }

    @Test void mutationsAtomiquesEtAucuneTraceDeModificationAnnulee() throws Exception {
        try (var s=sessions.openSession()) {
            var tx=s.beginTransaction();
            var i=intercepteur(s);
            var ctx=appel(AccesDemandes.class,"liste",null);
            when(ctx.proceed()).thenReturn(List.of());
            i.auditer(ctx);
            s.createNativeMutationQuery("update demande set statut='EN_COURS' where numero='MC-1'").executeUpdate();
            tx.rollback();
            assertTrue(lire("demande","MC-1").isEmpty());
            tx=s.beginTransaction();
            i.auditer(ctx);
            s.createNativeMutationQuery("update demande set statut='EN_COURS' where numero='MC-1'").executeUpdate();
            s.createNativeMutationQuery("insert into type_piece(code,libelle) values ('PLAN','Plan')").executeUpdate();
            s.createNativeMutationQuery("""
                    insert into piece_justificative(demande_id,type_piece_id,cle_stockage,mime,taille_octets)
                    select d.id,t.id,gen_random_uuid(),'image/png',100 from demande d cross join type_piece t
                    """).executeUpdate();
            s.createNativeMutationQuery("update piece_justificative set expire_le=current_date").executeUpdate();
            s.createNativeMutationQuery("delete from piece_justificative").executeUpdate();
            s.createNativeMutationQuery("""
                    insert into decision(id,demande_id,signataire_id,nature,signee_le)
                    select gen_random_uuid(),d.id,a.id,'ACCORD',now() from demande d cross join agent a
                    where a.sub_keycloak='sara'
                    """).executeUpdate();
            s.createNativeMutationQuery("""
                    insert into document_delivre(decision_id,numero,cle_stockage,taille,reference_qr,emis_le)
                    select id,'MC-DOC',gen_random_uuid(),80,gen_random_uuid(),now() from decision
                    """).executeUpdate();
            s.createNativeMutationQuery("update document_delivre set remis_le=now()").executeUpdate();
            tx.commit();
        }
        assertEquals("UPDATE",lire("demande","MC-1").getFirst().action());
        assertEquals(List.of("DELETE","UPDATE","INSERT"),lire("piece","").stream().map(LectureAudit.Ligne::action).toList());
        assertEquals(List.of("UPDATE","INSERT"),lire("document","").stream().map(LectureAudit.Ligne::action).toList());
    }

    @Test void paginationEtDatesInclusives() {
        sessions.inTransaction(s -> {
            var audit=ecriture(s);
            audit.tracer("LISTE","demande",List.of("P1","P2","P3"),"OK");
            var lecture=new LectureAudit();
            lecture.em=s;
            var jour=LocalDate.now(java.time.ZoneId.of("Africa/Casablanca"));
            var filtre=new LectureAudit.Filtre("sara","demande","",jour,jour);
            var page=lecture.page(filtre,0,2);
            assertEquals(2,page.size());
            assertEquals("P1",lecture.page(filtre,page.getLast().id(),2).getFirst().reference());
            assertTrue(lecture.page(new LectureAudit.Filtre("","","",jour.plusDays(1),null),0,50).isEmpty());
        });
    }
}
