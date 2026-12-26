package ma.municity.service;

import ma.municity.dto.Depot.Piece;
import ma.municity.dto.Depot.Type;

import java.io.IOException;
import java.io.InputStream;
import java.io.Serializable;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.logging.Logger;

// Seul le serveur connaît le nom temporaire. Aucun octet n'est conservé dans la session.
record JustificatifEnAttente(Piece piece, String fichier) implements Serializable {
    static JustificatifEnAttente recevoir(StockagePieces stockage, Type type, LocalDate expiration, String nom, String mime,
                                          InputStream flux) {
        Path chemin = null;
        try {
            byte[] contenu = flux.readNBytes(StockagePieces.MAX + 1);
            if (contenu.length > StockagePieces.MAX) throw new DepotRefuse(413, "taille");
            FormatPiece format = FormatPiece.verifier(nom, mime, contenu);
            chemin = stockage.creerFichierPrive(java.util.UUID.randomUUID());
            Files.write(chemin, contenu, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
            return new JustificatifEnAttente(new Piece(type, format.extension, contenu.length, expiration),
                    chemin.toString());
        } catch (IOException e) {
            if (chemin != null) supprimer(chemin);
            throw PieceRefusee.indisponible();
        }
    }

    byte[] contenu() {
        try (var flux = Files.newInputStream(Path.of(fichier), LinkOption.NOFOLLOW_LINKS)) {
            byte[] contenu = flux.readNBytes(piece.taille() + 1);
            if (contenu.length != piece.taille()) throw PieceRefusee.indisponible();
            return contenu;
        } catch (IOException e) {
            throw PieceRefusee.indisponible();
        }
    }

    void effacer() { supprimer(Path.of(fichier)); }

    private static void supprimer(Path chemin) {
        try {
            Files.deleteIfExists(chemin);
        } catch (IOException e) {
            Logger.getLogger(JustificatifEnAttente.class.getName()).warning("Échec du nettoyage du dépôt temporaire.");
        }
    }
}
