package ma.municity.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Version;

import java.util.UUID;

@Entity
public class Citoyen {

    @Id
    private UUID id;

    @Column(name = "sub_keycloak", nullable = false, unique = true)
    private String subKeycloak;

    @Column(nullable = false, length = 100)
    private String nom;

    @Column(nullable = false, length = 100)
    private String prenom;

    @Column(nullable = false, length = 254)
    private String email;

    @Version
    private long version;

    protected Citoyen() {
    }

    public UUID getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }
}
