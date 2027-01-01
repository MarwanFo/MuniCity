package ma.municity.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
public class Affectation extends Intervention {
    @ManyToOne(fetch = FetchType.LAZY) private Demande demande;
    private Instant fin;
}
