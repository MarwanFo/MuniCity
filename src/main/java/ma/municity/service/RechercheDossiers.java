package ma.municity.service;

import jakarta.annotation.Resource;
import jakarta.annotation.security.DeclareRoles;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.SessionContext;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Tuple;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import ma.municity.dto.FiltresDossiers;
import ma.municity.model.DossierRecherche;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Stateless
@DeclareRoles({"CITOYEN", "AGENT_GUICHET", "REGISSEUR", "RESPONSABLE_SERVICE", "INSTRUCTEUR"})
@RolesAllowed({"CITOYEN", "AGENT_GUICHET", "REGISSEUR", "RESPONSABLE_SERVICE", "INSTRUCTEUR"})
public class RechercheDossiers {
    private static final ZoneId ZONE = ZoneId.of("Africa/Casablanca");

    @Resource
    SessionContext contexte;
    @PersistenceContext(unitName = "municity")
    EntityManager em;

    public record Ligne(String numero, BigDecimal frais, String demarche, String statut,
                        String annexe, LocalDate date) {}
    public record Page(List<Ligne> lignes, long total, int numero, int pages) {}
    private record Agent(UUID id, UUID service, UUID annexe) {}
    private record Droits(String sujet, Agent agent, boolean citoyen, boolean guichet,
                          boolean regie, boolean responsable, boolean instructeur) {}

    public Page rechercher(FiltresDossiers filtres) {
        Droits droits = droits();
        if (droits == null || (droits.regie() && filtres.filtrePrive())) {
            return new Page(List.of(), 0, 1, 1);
        }

        var cb = em.getCriteriaBuilder();
        var comptage = cb.createQuery(Long.class);
        var dossier = comptage.from(DossierRecherche.class);
        comptage.select(cb.count(dossier)).where(conditions(cb, dossier, droits, filtres));
        long total = em.createQuery(comptage).getSingleResult();
        if (total == 0) return new Page(List.of(), 0, 1, 1);

        int pages = Math.toIntExact(1 + (total - 1) / FiltresDossiers.TAILLE);
        int numero = Math.min(filtres.page(), pages);
        var requete = cb.createTupleQuery();
        var d = requete.from(DossierRecherche.class);
        if (droits.regie()) {
            requete.multiselect(d.get("numero"), d.get("frais"));
        } else {
            requete.multiselect(d.get("numero"), d.get("frais"), d.get("demarche"),
                    d.get("statut"), d.get("annexe"), d.get("creation"));
        }
        requete.where(conditions(cb, d, droits, filtres))
                .orderBy(cb.desc(d.get("creation")), cb.asc(d.get("numero")));
        var lignes = em.createQuery(requete)
                .setFirstResult((numero - 1) * FiltresDossiers.TAILLE)
                .setMaxResults(FiltresDossiers.TAILLE).getResultList().stream()
                .map(t -> ligne(t, droits.regie())).toList();
        return new Page(lignes, total, numero, pages);
    }

    private static Ligne ligne(Tuple t, boolean regie) {
        String reference = t.get(0, String.class);
        BigDecimal frais = t.get(1, BigDecimal.class);
        if (regie) return new Ligne(reference, frais, null, null, null, null);
        return new Ligne(reference, frais, t.get(2, String.class), t.get(3, String.class),
                t.get(4, String.class), t.get(5, Instant.class).atZone(ZONE).toLocalDate());
    }

    private Droits droits() {
        var principal = contexte.getCallerPrincipal();
        if (principal == null || principal.getName().isBlank()) return null;
        boolean citoyen = contexte.isCallerInRole("CITOYEN");
        boolean guichet = contexte.isCallerInRole("AGENT_GUICHET");
        boolean regie = contexte.isCallerInRole("REGISSEUR");
        boolean responsable = contexte.isCallerInRole("RESPONSABLE_SERVICE");
        boolean instructeur = contexte.isCallerInRole("INSTRUCTEUR");
        Agent agent = null;
        if (guichet || regie || responsable || instructeur) {
            List<?> agents = em.createNativeQuery("""
                    SELECT id, service_id, annexe_id FROM agent WHERE sub_keycloak=?1 AND actif
                    """).setParameter(1, principal.getName()).getResultList();
            if (!agents.isEmpty()) {
                var a = (Object[]) agents.getFirst();
                agent = new Agent((UUID) a[0], (UUID) a[1], (UUID) a[2]);
            }
        }
        if (!citoyen && agent == null) return null;
        return new Droits(principal.getName(), agent, citoyen, guichet, regie, responsable, instructeur);
    }

    // Chaque requête Criteria possède sa propre racine, mais les règles sont identiques.
    private static Predicate[] conditions(CriteriaBuilder cb, Root<DossierRecherche> d,
                                          Droits droits, FiltresDossiers f) {
        List<Predicate> conditions = new ArrayList<>();
        conditions.add(perimetre(cb, d, droits));
        if (!f.numero().isEmpty()) conditions.add(contient(cb, d.get("numero"), f.numero()));
        if (!f.nom().isEmpty()) {
            var nom = d.<String>get("nom");
            var prenom = d.<String>get("prenom");
            conditions.add(cb.or(contient(cb, cb.concat(cb.concat(nom, " "), prenom), f.nom()),
                    contient(cb, cb.concat(cb.concat(prenom, " "), nom), f.nom())));
        }
        if (!f.demarche().isEmpty()) conditions.add(cb.or(contient(cb, d.get("demarche"), f.demarche()),
                contient(cb, d.get("codeDemarche"), f.demarche())));
        if (!f.statut().isEmpty()) conditions.add(cb.equal(d.get("statut"), f.statut()));
        if (!f.annexe().isEmpty()) conditions.add(cb.or(contient(cb, d.get("annexe"), f.annexe()),
                contient(cb, d.get("codeAnnexe"), f.annexe())));
        if (f.date() != null) {
            var creation = d.<Instant>get("creation");
            conditions.add(cb.greaterThanOrEqualTo(creation, f.date().atStartOfDay(ZONE).toInstant()));
            conditions.add(cb.lessThan(creation, f.date().plusDays(1).atStartOfDay(ZONE).toInstant()));
        }
        return conditions.toArray(Predicate[]::new);
    }

    private static Predicate contient(CriteriaBuilder cb, Expression<String> champ, String valeur) {
        // LOCATE traite % et _ comme des caractères littéraux.
        return cb.gt(cb.locate(cb.lower(champ), valeur.toLowerCase(Locale.ROOT)), 0);
    }

    private static Predicate perimetre(CriteriaBuilder cb, Root<DossierRecherche> d, Droits droits) {
        Predicate permis = droits.citoyen() ? cb.equal(d.get("proprietaire"), droits.sujet()) : cb.disjunction();
        Agent a = droits.agent();
        if (a == null) return permis;
        Predicate annexe = cb.equal(d.get("annexeId"), a.annexe());
        if (droits.guichet()) return cb.or(permis, annexe);
        Predicate mission = droits.regie() ? cb.conjunction() : cb.disjunction();
        if (droits.responsable()) mission = cb.or(mission, cb.equal(d.get("responsable"), a.id()));
        if (droits.instructeur()) {
            mission = cb.or(mission, cb.isMember(a.id(), d.<Set<UUID>>get("instructeurs")));
        }
        return cb.or(permis, cb.and(annexe, cb.equal(d.get("serviceId"), a.service()), mission));
    }
}
