package ma.municity.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.JoinTable;
import jakarta.persistence.JoinColumn;
import java.util.Set;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.util.UUID;

@Entity
@Table(name = "type_piece")
public class TypePiece {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true, length = 32)
    private String code;

    @Column(nullable = false, length = 160)
    private String libelle;

    @Version
    private long version;

    // Navigation inverse en lecture seule. Demarche.exigences porte aussi le caractère obligatoire.
    @ManyToMany
    @JoinTable(name = "exigence_piece", joinColumns = @JoinColumn(name = "type_piece_id"),
            inverseJoinColumns = @JoinColumn(name = "demarche_id"))
    private Set<Demarche> demarches;

    public String getLibelle() {
        return libelle;
    }
}
