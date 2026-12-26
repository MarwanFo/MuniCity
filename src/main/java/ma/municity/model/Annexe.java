package ma.municity.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Version;

import java.util.UUID;

@Entity
public class Annexe {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true, length = 32)
    private String code;

    @Column(nullable = false, length = 160)
    private String nom;

    @Column(nullable = false)
    private String rue;

    @Column(nullable = false, length = 100)
    private String ville;

    @Column(name = "code_postal", nullable = false, length = 10)
    private String codePostal;

    @Column(nullable = false)
    private boolean active;

    @Version
    private long version;

    public boolean isActive() {
        return active;
    }

    protected Annexe() {
    }

    public UUID getId() {
        return id;
    }

    public String getNom() {
        return nom;
    }
}
