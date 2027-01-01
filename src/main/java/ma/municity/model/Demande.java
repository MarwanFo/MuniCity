package ma.municity.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Entity
@NamedQuery(name = "Demande.parStatut", query = """
        select d.statut, count(d) from Demande d group by d.statut order by d.statut
        """)
public class Demande {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    private String numero;
    @ManyToOne(fetch = FetchType.LAZY) private Citoyen citoyen;
    @ManyToOne(fetch = FetchType.LAZY) private Annexe annexe;
    @ManyToOne(fetch = FetchType.LAZY) private Demarche demarche;
    @ManyToOne(fetch = FetchType.LAZY) private Agent responsable;
    private String statut;
    @Column(name = "frais_mad", precision = 12, scale = 2) private BigDecimal fraisMad;
    @Column(name = "cree_le", updatable = false) private Instant creeLe;
    @Version private long version;
    @OneToMany(mappedBy = "demande") private List<PieceJustificative> pieces;

    protected Demande() {}

    public Demande(String numero, Citoyen citoyen, Annexe annexe, Demarche demarche) {
        this.numero = numero;
        this.citoyen = citoyen;
        this.annexe = annexe;
        this.demarche = demarche;
        fraisMad = demarche.getFraisMad();
        statut = "BROUILLON";
    }

    @PrePersist
    void daterCreation() {
        if (creeLe == null) creeLe = Instant.now();
    }
}
