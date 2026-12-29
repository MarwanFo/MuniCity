package ma.municity.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
public class Delegation extends Intervention {
    @ManyToOne(fetch = FetchType.LAZY) private Agent responsable;
    @ManyToOne(fetch = FetchType.LAZY) private ServiceMunicipal service;
    @Column(name = "fin_exclusive") private Instant finExclusive;
    @Column(name = "revoquee_le") private Instant revoqueeLe;
}
