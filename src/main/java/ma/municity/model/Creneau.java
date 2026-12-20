package ma.municity.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

@Entity
public class Creneau {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "annexe_id")
    private Annexe annexe;

    @Column(nullable = false)
    private Instant debut;

    @Column(nullable = false)
    private Instant fin;

    @Column(nullable = false)
    private int capacite;

    @Version
    private long version;

    protected Creneau() {
    }

    public Annexe getAnnexe() {
        return annexe;
    }

    public Instant getDebut() {
        return debut;
    }

    public int getCapacite() {
        return capacite;
    }
}
