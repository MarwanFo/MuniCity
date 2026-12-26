package ma.municity.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Inheritance(strategy = InheritanceType.TABLE_PER_CLASS)
public abstract class Intervention {
    @Id private UUID id;
    @ManyToOne(fetch = FetchType.LAZY) private Agent instructeur;
    private Instant debut;
}
