package ma.municity.model;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Version;
import ma.municity.dto.ProfilCitoyen;

import java.time.Instant;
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

    @Column(unique = true, length = 32)
    private String cin;

    private String rue;

    @Column(length = 100)
    private String ville;

    @Column(name = "code_postal", length = 10)
    private String codePostal;

    @OneToOne(fetch = FetchType.LAZY, cascade = CascadeType.PERSIST)
    @JoinColumn(name = "foyer_id", unique = true)
    private Foyer foyer;

    @Column(name = "modifie_le")
    private Instant modifieLe;

    @Column(name = "archive_le")
    private Instant archiveLe;

    @Version
    private long version;

    protected Citoyen() {
    }

    public Citoyen(String sub, String email) {
        id = UUID.randomUUID();
        subKeycloak = sub;
        this.email = email;
    }

    public void modifier(ProfilCitoyen profil) {
        prenom = profil.prenom();
        nom = profil.nom();
        cin = profil.cin();
        rue = profil.rue();
        ville = profil.ville();
        codePostal = profil.codePostal();
        if (foyer == null) {
            foyer = new Foyer();
        }
        foyer.composer(Integer.parseInt(profil.adultes()), Integer.parseInt(profil.mineurs()));
        // Une modification du foyer seul doit aussi avancer la version du compte.
        modifieLe = Instant.now();
    }

    public ProfilCitoyen profil() {
        return new ProfilCitoyen(prenom, nom, cin, rue, ville, codePostal,
                foyer == null ? "" : Integer.toString(foyer.getAdultes()),
                foyer == null ? "" : Integer.toString(foyer.getMineurs()));
    }

    public long getVersion() {
        return version;
    }

    public boolean estArchive() {
        return archiveLe != null;
    }

    public void archiver() {
        archiveLe = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }
}
