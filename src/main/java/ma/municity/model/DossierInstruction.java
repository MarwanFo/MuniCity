package ma.municity.model;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.UUID;

@Entity
@Table(name = "demande")
public class DossierInstruction {
    @Id
    private UUID id;
    @Version
    private long version;
    private String statut;

    public void commencer() {
        if (!"SOUS_RESERVE".equals(statut)) statut = "EN_INSTRUCTION";
    }
}
