package ma.municity.audit;

import jakarta.annotation.security.PermitAll;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.Collection;
import java.util.LinkedHashSet;

@Stateless
@PermitAll
@TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
public class EcritureAudit {
    @PersistenceContext(unitName="municity")
    EntityManager em;
    @Inject
    ContexteAudit contexte;

    public void tracer(String action,String type,Collection<String> references,String resultat) {
        for (String ref : new LinkedHashSet<>(references)) {
            em.createNativeQuery("""
                    insert into journal_audit(acteur_sub,action,type_entite,reference_entite,ip,resultat,correlation_id)
                    values (?1,?2,?3,?4,?5,?6,?7)
                    """).setParameter(1,contexte.acteur()).setParameter(2,action).setParameter(3,type)
                    .setParameter(4,reference(ref)).setParameter(5,contexte.ip()).setParameter(6,resultat)
                    .setParameter(7,contexte.correlation()).executeUpdate();
        }
        if ("REFUS".equals(resultat)) contexte.refuser();
    }

    static String reference(Object valeur) {
        String ref=valeur==null ? "" : valeur.toString();
        return ref.matches("[A-Za-z0-9_:-]{1,128}") ? ref : "inconnue";
    }
}
