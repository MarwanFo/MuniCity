package ma.municity.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class Justificatifs {
    private Justificatifs() {}

    public record Type(UUID id, String libelle, boolean obligatoire) {}
    public record Piece(UUID id, String libelle, String mime, int taille, LocalDate expiration) {}
    public record Dossier(ApercuDemande demande, List<Type> types, List<Piece> pieces, boolean depotAutorise) {}
    public record Telechargement(String mime, String extension, byte[] contenu) {}
}
