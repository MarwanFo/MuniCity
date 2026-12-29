package ma.municity.service;

import jakarta.ejb.ApplicationException;

import java.util.Map;

@ApplicationException(rollback = true)
public class CompteRefuse extends RuntimeException {

    public enum Motif { ACCES, CONFLIT, SAISIE }

    private final Motif motif;
    private final Map<String, String> erreurs;

    CompteRefuse(Motif motif, String message) {
        super(message);
        this.motif = motif;
        this.erreurs = Map.of();
    }

    CompteRefuse(Map<String, String> erreurs) {
        super("Vérifiez les champs indiqués.");
        this.motif = Motif.SAISIE;
        this.erreurs = Map.copyOf(erreurs);
    }

    public Motif motif() {
        return motif;
    }

    public Map<String, String> erreurs() {
        return erreurs;
    }
}
