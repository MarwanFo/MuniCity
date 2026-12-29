package ma.municity.dto;

import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;

public final class Administration {
    private Administration() {}

    public record Annexe(UUID id, String code, String nom, String rue, String ville, String postal,
                         boolean active, long version) {}

    public record Service(UUID id, String code, String nom, boolean actif, long version) {}

    public record Demarche(UUID id, String code, String libelle, UUID service, String nomService,
                           int revision, int jours, BigDecimal frais, boolean active, long version,
                           String obligatoires, String facultatives) {}

    public record Publication(String code, String libelle, UUID service, int jours, BigDecimal frais,
                              String obligatoires, String facultatives) {}

    public enum Role {
        ADMIN, AGENT_GUICHET, INSTRUCTEUR, TECHNICIEN_VOIRIE, REGISSEUR, RESPONSABLE_SERVICE, CITOYEN
    }

    public record Utilisateur(String id, String login, boolean actif, Set<Role> roles) {
        public Utilisateur {
            roles = Set.copyOf(roles);
        }
    }
}
