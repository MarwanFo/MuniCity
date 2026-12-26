package ma.municity.dto;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Objects;
import java.util.List;
import java.util.UUID;

public final class Justificatifs {
    private Justificatifs() {}

    public record Type(UUID id, String libelle, boolean obligatoire) {}
    public record Piece(UUID id, String libelle, String mime, int taille, LocalDate expiration) {}
    public record Dossier(ApercuDemande demande, List<Type> types, List<Piece> pieces, boolean depotAutorise) {}
    public record Telechargement(String mime, String extension, byte[] contenu) {
        public Telechargement {
            contenu = contenu.clone();
        }

        @Override public byte[] contenu() { return contenu.clone(); }

        @Override public boolean equals(Object objet) {
            return objet instanceof Telechargement autre && Objects.equals(mime, autre.mime) && Objects.equals(extension, autre.extension)
                    && Arrays.equals(contenu, autre.contenu);
        }

        @Override public int hashCode() {
            return 31 * Objects.hash(mime, extension) + Arrays.hashCode(contenu);
        }

        @Override public String toString() {
            return "Telechargement[" + mime + ", " + contenu.length + " octets]";
        }
    }
}
