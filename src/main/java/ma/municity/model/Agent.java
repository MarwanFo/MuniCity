package ma.municity.model;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
public class Agent {
    @Id private UUID id;
    private String nom;
    private boolean actif;
    @ManyToOne(fetch = FetchType.LAZY) private Annexe annexe;
    @ManyToOne(fetch = FetchType.LAZY) private ServiceMunicipal service;
    @Version private long version;
}
