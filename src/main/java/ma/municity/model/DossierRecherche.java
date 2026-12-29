package ma.municity.model;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/** Projection de lecture pour la recherche Criteria. */
@Entity
@Table(name = "dossier_recherche")
public class DossierRecherche {
    @Id
    private UUID id;
    private String numero;
    private String statut;
    @Column(name = "frais_mad")
    private BigDecimal frais;
    @Column(name = "cree_le")
    private Instant creation;
    @Column(name = "responsable_id")
    private UUID responsable;
    @Column(name = "annexe_id")
    private UUID annexeId;
    private String annexe;
    @Column(name = "code_annexe")
    private String codeAnnexe;
    @Column(name = "service_id")
    private UUID serviceId;
    private String demarche;
    @Column(name = "code_demarche")
    private String codeDemarche;
    private String proprietaire;
    private String nom;
    private String prenom;

    @ElementCollection
    @CollectionTable(name = "instruction_autorisee", joinColumns = @JoinColumn(name = "demande_id"))
    @Column(name = "instructeur_id")
    private Set<UUID> instructeurs;

    protected DossierRecherche() {}
}
