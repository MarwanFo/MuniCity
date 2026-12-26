package ma.municity.service;

import jakarta.annotation.Resource;
import jakarta.ejb.EJBAccessException;
import jakarta.ejb.SessionContext;
import jakarta.interceptor.AroundInvoke;
import jakarta.interceptor.InvocationContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import java.util.UUID;

public class ProprieteReservation {
    @Resource
    SessionContext contexte;
    @PersistenceContext(unitName = "municity")
    EntityManager em;

    @AroundInvoke
    public Object verifier(InvocationContext appel) throws Exception {
        String sub = contexte.getCallerPrincipal().getName();
        Object[] args = appel.getParameters();
        // Les opérations de consultation de la branche A05 passent par la même vérification.
        boolean autorise = switch (appel.getMethod().getName()) {
            case "citoyenId" -> sub.equals(args[0]);
            // Un compte sans profil peut voir les disponibilités anonymisées de A05.
            case "creneauxAVenir" -> args[0] == null || appartient(args[0], sub);
            case "reserver" -> appartient(args[0], sub);
            case "creneauReserve" -> appartient(args[1], sub);
            default -> false;
        };
        if (!autorise) throw new EJBAccessException("Accès refusé");
        return appel.proceed();
    }

    private boolean appartient(Object id, String sub) {
        return id instanceof UUID && !em.createNativeQuery(
                "select id from citoyen where id=?1 and sub_keycloak=?2")
                .setParameter(1, id).setParameter(2, sub).getResultList().isEmpty();
    }
}
