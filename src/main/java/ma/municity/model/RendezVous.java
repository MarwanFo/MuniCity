package ma.municity.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.NamedQuery;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "rendez_vous")
@NamedQuery(name = "RendezVous.actifsParCreneau", query = """
        select new ma.municity.dto.PlaceOccupee(r.citoyen.id, r.numeroPlace)
        from RendezVous r
        where r.creneau = :creneau and r.statut in :statuts
        order by r.numeroPlace
        """)
public class RendezVous {

    public enum Statut { RESERVE, CONFIRME, ANNULE }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "citoyen_id")
    private Citoyen citoyen;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "creneau_id")
    private Creneau creneau;

    @Column(name = "numero_place", nullable = false)
    private int numeroPlace;

    @Column(name = "capacite_creneau", nullable = false, updatable = false)
    private int capaciteCreneau;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Statut statut;

    @Column(name = "reserve_le", nullable = false)
    private Instant reserveLe;

    @Version
    private long version;

    protected RendezVous() {
    }

    public RendezVous(Citoyen citoyen, Creneau creneau, int numeroPlace, Instant reserveLe) {
        this.citoyen = citoyen;
        this.creneau = creneau;
        this.numeroPlace = numeroPlace;
        this.capaciteCreneau = creneau.getCapacite();
        this.reserveLe = reserveLe;
        this.statut = Statut.RESERVE;
    }

    public UUID getId() {
        return id;
    }

    public UUID getCitoyenId() {
        return citoyen.getId();
    }

    public int getNumeroPlace() {
        return numeroPlace;
    }
}
