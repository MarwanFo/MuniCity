package ma.municity.model;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.NamedAttributeNode;
import jakarta.persistence.NamedEntityGraph;
import jakarta.persistence.NamedQuery;
import jakarta.persistence.NamedSubgraph;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Entity
@NamedQuery(name = "Demarche.publiees", query = """
        select d from Demarche d
        where d.active = true and d.service.actif = true
          and (:toutes = true or d.code = :code)
        order by d.libelle, d.code
        """)
@NamedEntityGraph(name = "Demarche.catalogue", attributeNodes = {
        @NamedAttributeNode("service"),
        @NamedAttributeNode(value = "exigences", subgraph = "pieces")
}, subgraphs = @NamedSubgraph(name = "pieces", attributeNodes = @NamedAttributeNode("typePiece")))
public class Demarche {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "service_id")
    private ServiceMunicipal service;

    @Column(nullable = false, length = 32)
    private String code;

    @Column(nullable = false)
    private int revision;

    @Column(nullable = false, length = 160)
    private String libelle;

    @Column(name = "delai_jours", nullable = false)
    private int delaiJours;

    @Column(name = "frais_mad", nullable = false, precision = 12, scale = 2)
    private BigDecimal fraisMad;

    @Column(nullable = false)
    private boolean active;

    @ElementCollection
    @CollectionTable(name = "exigence_piece", joinColumns = @JoinColumn(name = "demarche_id"))
    private List<ExigencePiece> exigences;

    @Version
    private long version;

    public String getCode() { return code; }
    public String getLibelle() { return libelle; }
    public int getDelaiJours() { return delaiJours; }
    public BigDecimal getFraisMad() { return fraisMad; }
    public ServiceMunicipal getService() { return service; }
    public List<ExigencePiece> getExigences() { return exigences; }
}
