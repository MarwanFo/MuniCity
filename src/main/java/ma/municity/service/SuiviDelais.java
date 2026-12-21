package ma.municity.service;

import jakarta.annotation.Resource;
import jakarta.annotation.security.DeclareRoles;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.SessionContext;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Stateless
@DeclareRoles({"INSTRUCTEUR", "RESPONSABLE_SERVICE", "AGENT_GUICHET", "REGISSEUR", "ADMIN"})
@RolesAllowed({"INSTRUCTEUR", "RESPONSABLE_SERVICE", "AGENT_GUICHET"})
public class SuiviDelais {
    @PersistenceContext(unitName = "municity")
    EntityManager em;
    @Resource
    SessionContext contexte;
    Clock horloge = Clock.systemUTC();

    public record Ligne(String numero, String code, String demarche, LocalDate depot,
                        LocalDate limite, long ecart) {}
    public record Tableau(LocalDate jour, List<Ligne> lignes, long retards, long urgents) {}

    public Tableau consulter(String code, boolean retardSeulement) {
        // Même base de fuseaux que le calcul du dépôt F-07, y compris autour de minuit.
        String dateLocale = (String) em.createNativeQuery("""
                SELECT to_char(CAST(?1 AS timestamptz) AT TIME ZONE 'Africa/Casablanca', 'YYYY-MM-DD')
                """).setParameter(1, horloge.instant()).getSingleResult();
        LocalDate jour = LocalDate.parse(dateLocale);
        var principal = contexte.getCallerPrincipal();
        boolean guichet = contexte.isCallerInRole("AGENT_GUICHET");
        boolean responsable = contexte.isCallerInRole("RESPONSABLE_SERVICE");
        boolean instructeur = contexte.isCallerInRole("INSTRUCTEUR");
        if (principal == null || principal.getName().isBlank() || !(guichet || responsable || instructeur)
                || contexte.isCallerInRole("REGISSEUR") || contexte.isCallerInRole("ADMIN")) {
            return new Tableau(jour, List.of(), 0, 0);
        }

        List<?> resultats = em.createNativeQuery("""
                SELECT d.numero, d.code, d.libelle, to_char(d.depot, 'YYYY-MM-DD'), to_char(d.date_limite, 'YYYY-MM-DD')
                FROM delai_dossier d JOIN agent a ON a.sub_keycloak = ?1
                    AND a.actif AND a.annexe_id = d.annexe_id
                WHERE (?2 OR (a.service_id = d.service_id AND (
                    (?3 AND d.responsable_id = a.id) OR
                    (?4 AND EXISTS (SELECT 1 FROM instruction_autorisee i
                                     WHERE i.demande_id = d.id AND i.instructeur_id = a.id)))))
                  AND (?5 = '' OR d.code = ?5)
                  AND (NOT ?6 OR d.date_limite < CAST(?7 AS date))
                ORDER BY d.date_limite, d.numero
                """).setParameter(1, principal.getName())
                .setParameter(2, guichet).setParameter(3, responsable).setParameter(4, instructeur)
                .setParameter(5, code).setParameter(6, retardSeulement)
                .setParameter(7, jour.toString()).getResultList();

        var lignes = resultats.stream().map(valeur -> {
            Object[] r = (Object[]) valeur;
            LocalDate limite = LocalDate.parse((String) r[4]);
            return new Ligne((String) r[0], (String) r[1], (String) r[2],
                    LocalDate.parse((String) r[3]), limite, ChronoUnit.DAYS.between(limite, jour));
        }).toList();
        return new Tableau(jour, lignes, lignes.stream().filter(l -> l.ecart() > 0).count(),
                lignes.stream().filter(l -> l.ecart() == 0).count());
    }
}
