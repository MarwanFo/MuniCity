package ma.municity.service;

import jakarta.ejb.ApplicationException;

@ApplicationException(rollback = true)
public class PieceRefusee extends RuntimeException {
    private final int statut;

    public PieceRefusee(int statut, String message) {
        super(message);
        this.statut = statut;
    }

    public int statut() { return statut; }

    public static PieceRefusee interdite() {
        return new PieceRefusee(403, "Accès refusé.");
    }

    static PieceRefusee indisponible() {
        return new PieceRefusee(503, "Stockage des pièces indisponible.");
    }
}
