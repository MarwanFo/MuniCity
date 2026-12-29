package ma.municity.service;

import jakarta.transaction.TransactionSynchronizationRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StockagePiecesTest {
    @TempDir Path racine;

    @Test
    void echecEnregistrementTransactionNettoieLeFichier() throws Exception {
        var stockage = new StockagePieces(racine);
        stockage.transactions = mock(TransactionSynchronizationRegistry.class);
        doThrow(IllegalStateException.class).when(stockage.transactions).registerInterposedSynchronization(any());
        assertThrows(PieceRefusee.class, () -> stockage.enregistrer(new byte[]{1, 2}));
        try (var fichiers = Files.list(racine)) {
            assertEquals(0, fichiers.count());
        }
    }

    @Test
    void refuseStockageDansLesDeploiementsEtCheminsRelatifs() throws Exception {
        for (Path chemin : new Path[]{Path.of("pieces"), Files.createDirectory(racine.resolve("deployments")),
                Files.createDirectory(racine.resolve("webapp"))}) {
            var stockage = new StockagePieces(chemin);
            var refus = assertThrows(PieceRefusee.class, () -> stockage.lire(UUID.randomUUID(), 4));
            assertEquals(503, refus.statut());
        }
    }

    @Test
    void neRenvoiePasUnFichierIncomplet() throws Exception {
        UUID cle = UUID.randomUUID();
        var stockage = new StockagePieces(racine);
        assertThrows(PieceRefusee.class, () -> stockage.lire(cle, 4));
        Files.write(racine.resolve(cle.toString()), new byte[]{1});
        assertThrows(PieceRefusee.class, () -> stockage.lire(cle, 4));
    }
}
