package ma.municity.service;

import jakarta.ejb.SessionContext;
import jakarta.transaction.Status;
import jakarta.transaction.Synchronization;
import jakarta.transaction.TransactionSynchronizationRegistry;
import ma.municity.dto.Depot.*;
import org.flywaydb.core.Flyway;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class DepotServiceIT {
    private final PostgreSQLContainer db = new PostgreSQLContainer("postgres:16-alpine");
    private SessionFactory sessions;
    @TempDir Path racine;
    private Vue vue;
    private JustificatifEnAttente document;

    @BeforeAll
    void demarrer() {
        db.start();
        Flyway.configure().dataSource(db.getJdbcUrl(), db.getUsername(), db.getPassword())
                .locations("classpath:db/migration", "classpath:acces", "classpath:pieces").load().migrate();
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

    @BeforeEach
    void preparer(@TempDir Path transit) throws Exception {
        vue = executer(1, s -> {
            var choix = s.demarches().getFirst();
            return new Vue(UUID.randomUUID(), 6, 6, List.of(), List.of(), choix, s.annexes().getFirst(),
                    s.demandeur(), "Extrait pour l’école", s.types(choix.id()), List.of(), null);
        });
        document = JustificatifEnAttente.recevoir(new StockagePieces(transit), vue.types().getFirst(), null, "acte.png", "image/png",
                new ByteArrayInputStream(FormatPieceTest.image("png")));
    }

    @AfterEach
    void nettoyer() {
        if (document != null) document.effacer();
    }

    private <T> T executer(int sujet, Function<DepotService, T> appel) {
        var service = new DepotService();
        service.contexte = mock(SessionContext.class);
        when(service.contexte.getCallerPrincipal()).thenReturn(() -> "20000000-0000-0000-0000-00000000000" + sujet);
        service.stockage = new StockagePieces(racine);
        service.stockage.transactions = mock(TransactionSynchronizationRegistry.class);
        List<Synchronization> fin = new ArrayList<>();
        doAnswer(a -> { fin.add(a.getArgument(0)); return null; })
                .when(service.stockage.transactions).registerInterposedSynchronization(any());
        try {
            T resultat = sessions.fromTransaction(em -> {
                service.em = em;
                return appel.apply(service);
            });
            fin.forEach(s -> s.afterCompletion(Status.STATUS_COMMITTED));
            return resultat;
        } catch (RuntimeException e) {
            fin.forEach(s -> s.afterCompletion(Status.STATUS_ROLLEDBACK));
            throw e;
        }
    }

    @Test
    void deuxConfirmationsConcurrentesUnDossierEtUneSeulePiece() throws Exception {
        var barriere = new CyclicBarrier(2);
        Callable<Recu> confirmation = () -> executer(1, service -> {
            try {
                barriere.await(15, TimeUnit.SECONDS);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
            return service.confirmer(vue, List.of(document));
        });
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(confirmation);
            var b = pool.submit(confirmation);
            Recu recu = a.get(30, TimeUnit.SECONDS);
            assertEquals(recu, b.get(30, TimeUnit.SECONDS));
            assertNotNull(recu.echeance());
        }
        sessions.inTransaction(em -> {
            var lignes = em.createNativeQuery("""
                    select d.informations,d.frais_mad,d.statut,d.echeance -
                    cast(d.depose_le at time zone 'Africa/Casablanca' as date),p.cle_stockage
                    from demande d join piece_justificative p on p.demande_id=d.id where d.id=?1
                    """).setParameter(1, vue.depot()).getResultList();
            assertEquals(1, lignes.size());
            Object[] ligne = (Object[]) lignes.getFirst();
            assertEquals(vue.informations(), ligne[0]);
            assertEquals(new BigDecimal("12.50"), ligne[1]);
            assertEquals("DEPOSEE", ligne[2]);
            assertEquals(1, ligne[3]);
            assertTrue(Files.isRegularFile(racine.resolve(ligne[4].toString())));
        });
        try (var fichiers = Files.list(racine)) {
            assertEquals(1, fichiers.count());
        }
    }

    @Test
    void refuseTiersEtFraisFalsifies() {
        var tiers = assertThrows(DepotRefuse.class, () -> executer(2, s -> s.confirmer(vue, List.of(document))));
        assertEquals(403, tiers.statut());
        var d = vue.demarche();
        var gratuit = new Demarche(d.id(), d.code(), d.libelle(), d.service(), d.revision(), BigDecimal.ZERO, d.jours());
        var falsifie = new Vue(vue.depot(), 6, 6, List.of(), List.of(), gratuit, vue.annexe(),
                vue.citoyen(), vue.informations(), vue.types(), List.of(), null);
        assertEquals("catalogue", assertThrows(DepotRefuse.class,
                () -> executer(1, s -> s.confirmer(falsifie, List.of(document)))).getMessage());
        assertEquals("manquante", assertThrows(DepotRefuse.class,
                () -> executer(1, s -> s.confirmer(vue, List.of()))).getMessage());
    }

    @Test
    void fichierIndisponibleAnnuleLaCreation() {
        document.effacer();
        assertThrows(PieceRefusee.class, () -> executer(1, s -> s.confirmer(vue, List.of(document))));
        sessions.inTransaction(em -> assertTrue(em.createNativeQuery("select id from demande where id=?1")
                .setParameter(1, vue.depot()).getResultList().isEmpty()));
    }
}
