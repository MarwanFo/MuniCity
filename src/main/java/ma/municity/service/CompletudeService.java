package ma.municity.service;

import jakarta.annotation.Resource;
import jakarta.annotation.security.DeclareRoles;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.ApplicationException;
import jakarta.ejb.SessionContext;
import jakarta.ejb.Stateless;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.validation.Validator;
import ma.municity.config.Correlation;
import ma.municity.service.DossierComplet.Controle;
import ma.municity.service.DossierComplet.Piece;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Stateless
@DeclareRoles({"INSTRUCTEUR", "RESPONSABLE_SERVICE", "ADMIN", "REGISSEUR"})
@RolesAllowed({"INSTRUCTEUR", "RESPONSABLE_SERVICE"})
public class CompletudeService {
    @PersistenceContext(unitName = "municity")
    EntityManager em;
    @Resource
    SessionContext contexte;
    @Resource
    Validator validation;
    @Inject
    Correlation correlation;

    @ApplicationException(rollback = true)
    public static class Refus extends RuntimeException {
        public final int statut;
        Refus(int statut, String cle) {
            super(cle);
            this.statut = statut;
        }
    }

    public record Dossier(String numero, String demarche, long version, Controle controle,
                          boolean complet, boolean reserve, boolean responsable,
                          boolean affecte, boolean alerte) {
        public boolean bloque() { return !complet && !reserve; }
    }

    private static final String PERIMETRE = """
            FROM demande d JOIN demarche m ON m.id=d.demarche_id
            JOIN agent a ON a.sub_keycloak=?1 AND a.actif AND a.service_id=m.service_id
                        AND a.annexe_id=d.annexe_id
            LEFT JOIN derogation_completude r ON r.demande_id=d.id
            WHERE d.statut IN ('DEPOSEE','EN_COURS','EN_INSTRUCTION','SOUS_RESERVE')
              AND ((?2 AND a.id=d.responsable_id) OR (?3 AND EXISTS (
                  SELECT 1 FROM affectation f WHERE f.demande_id=d.id AND f.instructeur_id=a.id
                    AND f.debut<=CURRENT_TIMESTAMP AND (f.fin IS NULL OR f.fin>CURRENT_TIMESTAMP))))
            """;

    private jakarta.persistence.Query requete(String sql, boolean ecriture) {
        var principal = contexte.getCallerPrincipal();
        boolean responsable = contexte.isCallerInRole("RESPONSABLE_SERVICE");
        boolean instructeur = !ecriture && contexte.isCallerInRole("INSTRUCTEUR");
        if (principal == null || principal.getName().isBlank() || (!responsable && !instructeur)
                || contexte.isCallerInRole("ADMIN") || contexte.isCallerInRole("REGISSEUR")) {
            throw new Refus(403, "interdit");
        }
        return em.createNativeQuery(sql).setParameter(1, principal.getName())
                .setParameter(2, responsable).setParameter(3, instructeur);
    }

    public List<String> numeros() {
        List<?> lignes = requete("SELECT d.numero " + PERIMETRE
                + " ORDER BY r.recue_le DESC NULLS LAST, d.cree_le DESC, d.numero", false).getResultList();
        return lignes.stream().map(String.class::cast).toList();
    }

    public Dossier consulter(String numero) {
        return charger(numero, false).dossier();
    }

    // Pour le passage en instruction, relire les pièces dans la transaction de l'appelant.
    public void exigerCompletude(String numero) {
        if (charger(numero, false).dossier().bloque()) throw new Refus(409, "bloque");
    }

    @RolesAllowed("RESPONSABLE_SERVICE")
    public void deroger(String numero, long version, String motif) {
        var cible = charger(numero, true);
        Dossier dossier = cible.dossier();
        if (version != dossier.version() || !dossier.bloque()) throw new Refus(409, "modifie");
        if (motif == null || motif.length() > 1000 || !motif.matches("(?sU).*\\S.*")
                || motif.indexOf(0) >= 0) throw new Refus(400, "motif");
        if (!dossier.affecte()) throw new Refus(409, "sansAgent");

        em.createNativeQuery("""
                INSERT INTO derogation_completude
                    (demande_id,responsable_id,instructeur_id,justification,correlation_id)
                VALUES (?1,?2,?3,?4,?5)
                """).setParameter(1, cible.id()).setParameter(2, cible.agent())
                .setParameter(3, cible.instructeur()).setParameter(4, motif.strip())
                .setParameter(5, correlation.id()).executeUpdate();
        em.createNativeQuery("""
                UPDATE demande SET statut='SOUS_RESERVE', version=version+1 WHERE id=?1
                """).setParameter(1, cible.id()).executeUpdate();
    }

    private record Cible(UUID id, UUID agent, UUID instructeur, Dossier dossier) {}

    private Cible charger(String numero, boolean ecriture) {
        if (numero == null || !numero.matches("[A-Za-z0-9_-]{1,64}")) throw new Refus(404, "introuvable");
        String sql = """
                SELECT d.id, a.id, d.demarche_id, m.libelle, d.version, d.responsable_id=a.id,
                       r.id IS NOT NULL, r.recue_le IS NOT NULL AND r.instructeur_id=a.id,
                       CAST(CURRENT_TIMESTAMP AT TIME ZONE 'Africa/Casablanca' AS date)
                """ + PERIMETRE + " AND d.numero=?4" + (ecriture ? " FOR UPDATE OF d FOR SHARE OF a" : "");
        List<?> lignes = requete(sql, ecriture).setParameter(4, numero).getResultList();
        if (lignes.isEmpty()) throw new Refus(404, "introuvable");
        var row = (Object[]) lignes.getFirst();
        UUID id = (UUID) row[0];
        UUID agent = (UUID) row[1];
        boolean responsable = Boolean.TRUE.equals(row[5]) && contexte.isCallerInRole("RESPONSABLE_SERVICE");
        var controle = new Controle(((java.sql.Date) row[8]).toLocalDate(), pieces(id, (UUID) row[2]));
        UUID instructeur = responsable ? instructeur(id, agent, ecriture) : null;
        var dossier = new Dossier(numero, (String) row[3], (long) row[4], controle,
                validation.validate(controle).isEmpty(), (boolean) row[6], responsable,
                instructeur != null, (boolean) row[7]);
        return new Cible(id, agent, instructeur, dossier);
    }

    private UUID instructeur(UUID id, UUID responsable, boolean verrou) {
        List<?> agents = em.createNativeQuery("""
                SELECT i.id FROM affectation f JOIN agent i ON i.id=f.instructeur_id
                JOIN agent a ON a.id=?2 AND i.id<>a.id AND i.service_id=a.service_id AND i.annexe_id=a.annexe_id
                WHERE f.demande_id=?1 AND i.actif AND f.debut<=CURRENT_TIMESTAMP
                  AND (f.fin IS NULL OR f.fin>CURRENT_TIMESTAMP)
                """ + (verrou ? " FOR SHARE OF f,i" : ""))
                .setParameter(1, id).setParameter(2, responsable).getResultList();
        return agents.size() == 1 ? (UUID) agents.getFirst() : null;
    }

    private List<Piece> pieces(UUID id, UUID demarche) {
        // La version déposée en dernier remplace les justificatifs antérieurs du même type.
        List<?> lignes = em.createNativeQuery("""
                SELECT t.libelle, e.obligatoire, p.id IS NOT NULL, p.expire_le
                FROM exigence_piece e JOIN type_piece t ON t.id=e.type_piece_id
                LEFT JOIN LATERAL (
                    SELECT id, expire_le FROM piece_justificative
                    WHERE demande_id=?1 AND type_piece_id=t.id
                    ORDER BY depose_le DESC, id DESC LIMIT 1
                ) p ON TRUE
                WHERE e.demarche_id=?2 ORDER BY e.obligatoire DESC, t.libelle, t.id
                """).setParameter(1, id).setParameter(2, demarche).getResultList();
        return lignes.stream().map(Object[].class::cast)
                .map(r -> new Piece((String) r[0], (boolean) r[1], (boolean) r[2],
                        r[3] == null ? null : ((java.sql.Date) r[3]).toLocalDate())).toList();
    }
}
