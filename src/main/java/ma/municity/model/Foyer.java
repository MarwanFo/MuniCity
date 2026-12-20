package ma.municity.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;

import java.util.UUID;

@Entity
public class Foyer {

    @Id
    private UUID id = UUID.randomUUID();

    @Column(nullable = false, unique = true, updatable = false)
    private UUID reference = UUID.randomUUID();

    @Column(nullable = false)
    private int adultes;

    @Column(nullable = false)
    private int mineurs;

    protected Foyer() {
    }

    void composer(int adultes, int mineurs) {
        this.adultes = adultes;
        this.mineurs = mineurs;
    }

    public int getAdultes() {
        return adultes;
    }

    public int getMineurs() {
        return mineurs;
    }
}
