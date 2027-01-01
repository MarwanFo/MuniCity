package ma.municity.service;

import jakarta.annotation.Resource;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Status;
import jakarta.transaction.Synchronization;
import jakarta.transaction.TransactionSynchronizationRegistry;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.UUID;
import java.util.logging.Logger;

@ApplicationScoped
public class StockagePieces {
    public static final int MAX = 10 * 1024 * 1024;
    private static final Logger LOG = Logger.getLogger(StockagePieces.class.getName());
    @Resource
    TransactionSynchronizationRegistry transactions;
    private final Path racine;

    public StockagePieces() {
        String chemin = System.getenv("MUNICITY_PIECES_DIR");
        racine = chemin == null || chemin.isBlank() ? null : Path.of(chemin);
    }

    StockagePieces(Path racine) { this.racine = racine; }

    private Path fichier(UUID cle) throws IOException {
        if (racine == null || !racine.isAbsolute() || Files.isSymbolicLink(racine)) {
            throw PieceRefusee.indisponible();
        }
        Path dossier = racine.toRealPath();
        if (!Files.isDirectory(dossier)) throw PieceRefusee.indisponible();
        for (Path parent : dossier) {
            String partie = parent.toString();
            if (partie.equalsIgnoreCase("deployments") || partie.equalsIgnoreCase("webapp")
                    || partie.endsWith(".war")) throw PieceRefusee.indisponible();
        }
        return dossier.resolve(cle.toString());
    }

    Path creerFichierPrive(UUID cle) throws IOException {
        Path chemin = fichier(cle);
        return Files.getFileStore(chemin.getParent()).supportsFileAttributeView("posix")
                ? Files.createFile(chemin, PosixFilePermissions.asFileAttribute(
                        PosixFilePermissions.fromString("rw-------")))
                : Files.createFile(chemin);
    }

    UUID enregistrer(byte[] contenu) {
        UUID cle = UUID.randomUUID();
        try {
            Path cible = creerFichierPrive(cle);
            try {
                transactions.registerInterposedSynchronization(new Synchronization() {
                    @Override public void beforeCompletion() {}
                    @Override public void afterCompletion(int statut) {
                        if (statut != Status.STATUS_COMMITTED) supprimer(cible);
                    }
                });
                Files.write(cible, contenu, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
                return cle;
            } catch (IOException | RuntimeException erreur) {
                supprimer(cible);
                throw PieceRefusee.indisponible();
            }
        } catch (IOException e) {
            throw PieceRefusee.indisponible();
        }
    }

    byte[] lire(UUID cle, int taille) {
        try {
            Path source = fichier(cle);
            if (!Files.isRegularFile(source, LinkOption.NOFOLLOW_LINKS) || taille < 1 || taille > MAX) {
                throw PieceRefusee.indisponible();
            }
            try (var flux = Files.newInputStream(source, LinkOption.NOFOLLOW_LINKS)) {
                byte[] contenu = flux.readNBytes(taille + 1);
                if (contenu.length != taille) throw PieceRefusee.indisponible();
                return contenu;
            }
        } catch (IOException e) {
            throw PieceRefusee.indisponible();
        }
    }

    private static void supprimer(Path fichier) {
        try {
            Files.deleteIfExists(fichier);
        } catch (IOException e) {
            LOG.severe("Échec du nettoyage du justificatif " + fichier.getFileName());
        }
    }
}
