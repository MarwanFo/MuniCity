package ma.municity.service;

import jakarta.ejb.SessionContext;
import jakarta.transaction.Status;
import jakarta.transaction.Synchronization;
import jakarta.transaction.TransactionSynchronizationRegistry;
import org.flywaydb.core.Flyway;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PieceServiceIT {
    private static final UUID TYPE = UUID.fromString("30000000-0000-0000-0000-000000000009");
    private static final String DOSSIER = "MC-1001";
    private final PostgreSQLContainer db = new PostgreSQLContainer("postgres:16-alpine");
    private SessionFactory sessions;
    @TempDir Path racine;
    private byte[] image;

    @BeforeAll
    void demarrer() throws Exception {
        db.start();
        Flyway.configure().dataSource(db.getJdbcUrl(), db.getUsername(), db.getPassword())
                .locations("classpath:db/migration", "classpath:acces", "classpath:pieces").load().migrate();
        sessions = new Configuration()
                .setProperty("hibernate.connection.url", db.getJdbcUrl())
                .setProperty("hibernate.connection.username", db.getUsername())
                .setProperty("hibernate.connection.password", db.getPassword()).buildSessionFactory();
        image = FormatPieceTest.image("png");
    }

    @BeforeEach
    void vider() {
        sessions.inTransaction(em -> em.createNativeQuery("delete from piece_justificative").executeUpdate());
    }

    @AfterAll
    void arreter() {
        if (sessions != null) sessions.close();
        db.stop();
    }

    private <T> T executer(int sujet, String role, Function<PieceService, T> appel) {
        var service = new PieceService();
        service.contexte = mock(SessionContext.class);
        when(service.contexte.getCallerPrincipal()).thenReturn(() -> "20000000-0000-0000-0000-00000000000" + sujet);
        when(service.contexte.isCallerInRole(role)).thenReturn(true);
        service.acces = new AccesDemandes();
        service.acces.contexte = service.contexte;
        service.stockage = new StockagePieces(racine);
        service.stockage.transactions = mock(TransactionSynchronizationRegistry.class);
        List<Synchronization> fin = new ArrayList<>();
        doAnswer(a -> { fin.add(a.getArgument(0)); return null; })
                .when(service.stockage.transactions).registerInterposedSynchronization(any());
        try {
            T valeur = sessions.fromTransaction(em -> {
                service.em = em;
                service.acces.em = em;
                return appel.apply(service);
            });
            fin.forEach(s -> s.afterCompletion(Status.STATUS_COMMITTED));
            return valeur;
        } catch (RuntimeException e) {
            fin.forEach(s -> s.afterCompletion(Status.STATUS_ROLLEDBACK));
            throw e;
        }
    }

    private UUID deposer(PieceService s) {
        return s.deposer(DOSSIER, TYPE, LocalDate.of(2030, 1, 20),
                "../../nom-prive.png", "image/png", new ByteArrayInputStream(image));
    }

    @Test
    void depotEtLectureSansNomOriginalNiOctetsEnBase() throws Exception {
        UUID id = executer(1, "CITOYEN", this::deposer);
        var dossier = executer(1, "CITOYEN", s -> s.ouvrir(DOSSIER));
        assertTrue(dossier.depotAutorise());
        assertEquals(2, dossier.types().size());
        assertEquals(LocalDate.of(2030, 1, 20), dossier.pieces().getFirst().expiration());
        assertEquals(id, dossier.pieces().getFirst().id());
        assertEquals(List.of(DOSSIER), executer(1, "CITOYEN",
                s -> s.demandes().stream().map(d -> d.numero()).toList()));
        try (var fichiers = Files.list(racine)) {
            var noms = fichiers.map(p -> p.getFileName().toString()).toList();
            assertEquals(1, noms.size());
            assertNotEquals(id, UUID.fromString(noms.getFirst()));
        }
        var lecture = executer(1, "CITOYEN", s -> s.telecharger(id));
        assertEquals("image/png", lecture.mime());
        assertArrayEquals(image, lecture.contenu());
        assertArrayEquals(image, executer(3, "INSTRUCTEUR", s -> s.telecharger(id).contenu()));
        assertFalse(executer(3, "INSTRUCTEUR", s -> s.ouvrir(DOSSIER)).depotAutorise());
    }

    @Test
    void interditTiersEtRolesExclusMemeEnCumul() {
        UUID id = executer(1, "CITOYEN", this::deposer);
        assertThrows(PieceRefusee.class, () -> executer(2, "CITOYEN", s -> s.telecharger(id)));
        assertThrows(PieceRefusee.class, () -> executer(2, "CITOYEN", this::deposer));
        assertThrows(PieceRefusee.class, () -> executer(3, "INSTRUCTEUR", this::deposer));
        assertThrows(PieceRefusee.class, () -> executer(1, "CITOYEN", s -> s.telecharger(UUID.randomUUID())));
        for (String role : List.of("ADMIN", "REGISSEUR")) {
            assertThrows(PieceRefusee.class, () -> executer(1, "CITOYEN", s -> {
                when(s.contexte.isCallerInRole(role)).thenReturn(true);
                return s.telecharger(id);
            }));
        }
    }

    @Test
    void limiteReelleEtTypeNonAttenduAvantEcriture() throws Exception {
        PieceRefusee refus = assertThrows(PieceRefusee.class, () -> executer(1, "CITOYEN", s ->
                s.deposer(DOSSIER, TYPE, null, "photo.png", "image/png",
                        new ByteArrayInputStream(new byte[StockagePieces.MAX + 1]))));
        assertEquals(413, refus.statut());
        assertThrows(PieceRefusee.class, () -> executer(1, "CITOYEN", s ->
                s.deposer(DOSSIER, UUID.randomUUID(), null, "a.png", "image/png", new ByteArrayInputStream(image))));
        try (var fichiers = Files.list(racine)) {
            assertEquals(0, fichiers.count());
        }
    }

    @Test
    void rollbackApresEcritureSupprimeLeFichierEtLaLigne() throws Exception {
        assertThrows(IllegalStateException.class, () -> executer(1, "CITOYEN", s -> {
            deposer(s);
            throw new IllegalStateException("Annulation de la transaction");
        }));
        try (var fichiers = Files.list(racine)) {
            assertEquals(0, fichiers.count());
        }
        assertTrue(executer(1, "CITOYEN", s -> s.ouvrir(DOSSIER)).pieces().isEmpty());
    }
}
