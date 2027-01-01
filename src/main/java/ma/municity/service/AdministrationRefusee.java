package ma.municity.service;

import jakarta.ejb.ApplicationException;

@ApplicationException(rollback = true)
public class AdministrationRefusee extends RuntimeException {
    private final int statut;

    public AdministrationRefusee(int statut, String message) {
        super(message);
        this.statut = statut;
    }

    public int statut() {
        return statut;
    }

    static AdministrationRefusee conflit() {
        return new AdministrationRefusee(409, "Code déjà utilisé ou données modifiées. Rechargez la page.");
    }
}
