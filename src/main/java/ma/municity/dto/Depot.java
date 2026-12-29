package ma.municity.dto;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class Depot {
    private Depot() {}

    public record Demarche(UUID id, String code, String libelle, String service, int revision,
                           BigDecimal frais, int jours) implements Serializable {}
    public record Annexe(UUID id, String nom, String ville) implements Serializable {}
    public record Citoyen(UUID id, String prenom, String nom, String email) implements Serializable {}
    public record Type(UUID id, String nom, boolean obligatoire) implements Serializable {}
    public record Piece(Type type, String format, int taille, LocalDate expiration) implements Serializable {}
    public record Recu(String numero, LocalDate echeance) implements Serializable {}

    public record Vue(UUID depot, int etape, long version, List<Demarche> demarches, List<Annexe> annexes,
                      Demarche demarche, Annexe annexe, Citoyen citoyen, String informations,
                      List<Type> types, List<Piece> pieces, Recu recu) {}
}
