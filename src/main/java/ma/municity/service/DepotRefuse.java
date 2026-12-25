package ma.municity.service;

import jakarta.ejb.ApplicationException;

@ApplicationException(rollback = true)
public class DepotRefuse extends RuntimeException {
    private final int statut;

    public DepotRefuse(int statut, String cle) {
        super(cle);
        this.statut = statut;
    }

    public int statut() { return statut; }

    static DepotRefuse conflit() { return new DepotRefuse(409, "conflit"); }
    static DepotRefuse interdit() { return new DepotRefuse(403, "interdit"); }
}
