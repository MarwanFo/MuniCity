package ma.municity.service;

import jakarta.ejb.ApplicationException;

@ApplicationException(rollback = true)
public class ReservationRefusee extends RuntimeException {

    public enum Motif {
        CITOYEN_INCONNU, CRENEAU_INCONNU, CRENEAU_COMMENCE, DEJA_RESERVE, CRENEAU_COMPLET,
        QUOTA_ATTEINT, SUSPENSION
    }

    private final Motif motif;

    public ReservationRefusee(Motif motif, String message) {
        super(message);
        this.motif = motif;
    }

    public Motif getMotif() {
        return motif;
    }
}
