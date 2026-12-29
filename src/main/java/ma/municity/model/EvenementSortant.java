package ma.municity.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "evenement_sortant")
public class EvenementSortant {
    @Id private UUID id;
    private String type;
    private int tentatives;
    @Column(name = "publie_le") private Instant publieLe;
}
