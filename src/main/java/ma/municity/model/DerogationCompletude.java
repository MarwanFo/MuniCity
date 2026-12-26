package ma.municity.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "derogation_completude")
public class DerogationCompletude {
    @Id private UUID id;
    @OneToOne(fetch = FetchType.LAZY) private Demande demande;
    @ManyToOne(fetch = FetchType.LAZY) private Agent responsable;
    @ManyToOne(fetch = FetchType.LAZY) private Agent instructeur;
    @Column(name = "accordee_le") private Instant accordeeLe;
    @Column(name = "recue_le") private Instant recueLe;
}
