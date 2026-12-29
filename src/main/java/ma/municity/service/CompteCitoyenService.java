package ma.municity.service;

import jakarta.annotation.Resource;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.SessionContext;
import jakarta.ejb.Stateless;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import jakarta.json.JsonValue;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;
import jakarta.security.enterprise.identitystore.openid.OpenIdContext;
import ma.municity.dto.CompteCitoyen;
import ma.municity.dto.ProfilCitoyen;
import ma.municity.model.Citoyen;

import java.sql.SQLException;

import static ma.municity.service.CompteRefuse.Motif.ACCES;
import static ma.municity.service.CompteRefuse.Motif.CONFLIT;

@Stateless
@RolesAllowed("CITOYEN")
public class CompteCitoyenService {

    @PersistenceContext(unitName = "municity")
    EntityManager em;

    @Resource
    SessionContext session;

    @Inject
    Instance<OpenIdContext> identite;

    public CompteCitoyen consulter() {
        Citoyen citoyen = chercher(sujet(), LockModeType.NONE);
        if (citoyen == null) {
            return new CompteCitoyen(null, -1, false);
        }
        return new CompteCitoyen(citoyen.estArchive() ? null : citoyen.profil(),
                citoyen.getVersion(), citoyen.estArchive());
    }

    public void enregistrer(ProfilCitoyen profil, long version) {
        String sub = sujet();
        var erreurs = profil.erreurs();
        if (!erreurs.isEmpty()) {
            throw new CompteRefuse(erreurs);
        }
        Citoyen citoyen = chercher(sub, LockModeType.PESSIMISTIC_WRITE);
        boolean creation = citoyen == null;
        if (creation && version == -1) {
            citoyen = new Citoyen(sub, emailVerifie(sub));
        } else {
            verifierVersion(citoyen, version);
        }
        // Éviter qu'une collision normale fasse journaliser la CIN par le pilote SQL.
        if (!em.createQuery("select c.id from Citoyen c where c.cin = :cin and c.subKeycloak <> :sub",
                        java.util.UUID.class)
                .setParameter("cin", profil.cin()).setParameter("sub", sub).getResultList().isEmpty()) {
            throw conflitIdentite();
        }
        citoyen.modifier(profil);
        try {
            // Propager PERSIST au nouveau foyer, y compris pour un compte déjà géré issu de V2.
            em.persist(citoyen);
            em.flush();
        } catch (PersistenceException e) {
            // Une autre transaction peut avoir créé le compte ou enregistré la même CIN.
            for (Throwable cause = e; cause != null; cause = cause.getCause()) {
                if (cause instanceof SQLException sql && "23505".equals(sql.getSQLState())) {
                    throw conflitIdentite();
                }
            }
            throw e;
        }
    }

    public void archiver(long version) {
        Citoyen citoyen = chercher(sujet(), LockModeType.PESSIMISTIC_WRITE);
        verifierVersion(citoyen, version);
        citoyen.archiver();
    }

    private static CompteRefuse conflitIdentite() {
        return new CompteRefuse(CONFLIT, "Compte ou CIN déjà enregistré. Vérifiez vos informations.");
    }

    private String sujet() {
        var principal = session.getCallerPrincipal();
        if (principal == null || principal.getName() == null || principal.getName().isBlank()) {
            throw new CompteRefuse(ACCES, "Identité indisponible.");
        }
        return principal.getName();
    }

    private Citoyen chercher(String sub, LockModeType verrou) {
        return em.createQuery("select c from Citoyen c where c.subKeycloak = :sub", Citoyen.class)
                .setParameter("sub", sub).setLockMode(verrou).getResultList().stream().findFirst().orElse(null);
    }

    private static void verifierVersion(Citoyen citoyen, long version) {
        if (citoyen == null || citoyen.estArchive() || citoyen.getVersion() != version) {
            throw new CompteRefuse(CONFLIT, "Ce compte a changé. Rechargez la page avant de continuer.");
        }
    }

    private String emailVerifie(String sub) {
        if (identite.isResolvable()) {
            OpenIdContext contexte = identite.get();
            var claims = contexte.getClaimsJson();
            if (sub.equals(contexte.getSubject()) && claims != null
                    && JsonValue.TRUE.equals(claims.get("email_verified"))) {
                String email = claims.getString("email", "");
                if (email.length() <= 254 && email.matches("[^@\\s]+@[^@\\s]+")) {
                    return email;
                }
            }
        }
        throw new CompteRefuse(ACCES, "Une adresse e-mail vérifiée par Keycloak est nécessaire.");
    }
}
