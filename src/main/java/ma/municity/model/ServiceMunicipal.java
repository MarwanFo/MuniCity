package ma.municity.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.util.UUID;

@Entity
@Table(name = "service")
public class ServiceMunicipal {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true, length = 32)
    private String code;

    @Column(nullable = false, length = 160)
    private String nom;

    @Column(nullable = false)
    private boolean actif;

    @Version
    private long version;

    public String getNom() {
        return nom;
    }

    public String getCode() {
        return code;
    }
}
