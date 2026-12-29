package ma.municity.service;

import jakarta.annotation.Resource;
import jakarta.annotation.security.DeclareRoles;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.SessionContext;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import ma.municity.dto.ApercuDemande;

import java.math.BigDecimal;
import java.util.List;

@Stateless
@DeclareRoles({"CITOYEN", "INSTRUCTEUR", "RESPONSABLE_SERVICE", "AGENT_GUICHET", "REGISSEUR",
        "ADMIN", "TECHNICIEN_VOIRIE"})
@RolesAllowed({"CITOYEN", "INSTRUCTEUR", "RESPONSABLE_SERVICE", "AGENT_GUICHET", "REGISSEUR"})
public class AccesDemandes {
    @Resource
    SessionContext contexte;
    @PersistenceContext(unitName = "municity")
    EntityManager em;

    // Le filtrage précède la limite, pour une liste comme pour une URL directe.
    private static final String LECTURE = """
            select d.numero, case when ?3 then null else m.libelle end,
                   case when ?3 then null else d.statut end, d.frais_mad
              from demande d join demarche m on m.id=d.demarche_id
              join citoyen c on c.id=d.citoyen_id
              left join agent a on a.sub_keycloak=?1 and a.actif and a.annexe_id=d.annexe_id
             where (?2='' or d.numero=?2) and (
                (?4 and c.sub_keycloak=?1)
                or (a.id is not null and (
                    ?5
                    or (a.service_id=m.service_id and (
                        ?3 or (?6 and a.id=d.responsable_id)
                        or (?7 and (
                            exists (select 1 from affectation f where f.demande_id=d.id
                                and f.instructeur_id=a.id and f.debut<=current_timestamp
                                and (f.fin is null or current_timestamp<f.fin))
                            or exists (select 1 from delegation g join agent r on r.id=g.responsable_id
                                where g.instructeur_id=a.id and g.responsable_id=d.responsable_id
                                and r.actif and r.annexe_id=d.annexe_id and r.service_id=m.service_id
                                and g.service_id=m.service_id and g.revoquee_le is null
                                and g.debut<=current_timestamp and current_timestamp<g.fin_exclusive)
                        ))
                    ))
                ))
             ) order by d.cree_le desc, d.numero
            """;

    public List<ApercuDemande> liste() {
        return lire("");
    }

    public ApercuDemande consulter(String numero) {
        if (numero == null || !numero.matches("[A-Za-z0-9_-]{1,64}")) return null;
        return lire(numero).stream().findFirst().orElse(null);
    }

    private List<ApercuDemande> lire(String numero) {
        var principal = contexte.getCallerPrincipal();
        if (principal == null || principal.getName().isBlank()) return List.of();
        List<?> lignes = em.createNativeQuery(LECTURE)
                .setParameter(1, principal.getName()).setParameter(2, numero)
                .setParameter(3, contexte.isCallerInRole("REGISSEUR"))
                .setParameter(4, contexte.isCallerInRole("CITOYEN"))
                .setParameter(5, contexte.isCallerInRole("AGENT_GUICHET"))
                .setParameter(6, contexte.isCallerInRole("RESPONSABLE_SERVICE"))
                .setParameter(7, contexte.isCallerInRole("INSTRUCTEUR"))
                .setMaxResults(50).getResultList();
        return lignes.stream().map(Object[].class::cast)
                .map(r -> new ApercuDemande((String) r[0], (String) r[1], (String) r[2], (BigDecimal) r[3]))
                .toList();
    }
}
