package ma.municity.service;

import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import java.util.UUID;

@Stateless
public class ReceptionAlerte {
    @PersistenceContext(unitName = "municity")
    EntityManager em;

    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public void enregistrer(String evenement, String destinataire) {
        int lignes = em.createNativeQuery("""
                UPDATE derogation_completude SET recue_le=COALESCE(recue_le,clock_timestamp())
                WHERE id=?1 AND instructeur_id=?2
                """).setParameter(1, UUID.fromString(evenement))
                .setParameter(2, UUID.fromString(destinataire)).executeUpdate();
        if (lignes != 1) throw new IllegalArgumentException("Alerte inconnue");
    }
}
