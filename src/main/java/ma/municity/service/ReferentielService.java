package ma.municity.service;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import ma.municity.dto.Administration.*;

import java.math.BigDecimal;
import java.util.*;

import static ma.municity.service.AdministrationRefusee.conflit;

@Stateless
@RolesAllowed("ADMIN")
public class ReferentielService {
    @PersistenceContext
    EntityManager em;

    public List<Annexe> annexes() {
        return lignes("select id, code, nom, rue, ville, code_postal, active, version from annexe order by nom")
                .stream().map(r -> new Annexe((UUID) r[0], (String) r[1], (String) r[2], (String) r[3],
                        (String) r[4], (String) r[5], (boolean) r[6], (long) r[7])).toList();
    }

    public List<Service> services() {
        return lignes("select id, code, nom, actif, version from service order by nom")
                .stream().map(r -> new Service((UUID) r[0], (String) r[1], (String) r[2],
                        (boolean) r[3], (long) r[4])).toList();
    }

    public List<Demarche> demarches() {
        return lignes("""
                select distinct on (d.code) d.id, d.code, d.libelle, s.id, s.nom, d.revision,
                       d.delai_jours, d.frais_mad, d.active, d.version,
                       string_agg(t.libelle, chr(10) order by t.libelle) filter (where e.obligatoire),
                       string_agg(t.libelle, chr(10) order by t.libelle) filter (where not e.obligatoire)
                from demarche d join service s on s.id=d.service_id
                left join exigence_piece e on e.demarche_id=d.id
                left join type_piece t on t.id=e.type_piece_id
                group by d.id, s.id order by d.code, d.revision desc
                """).stream().map(r -> new Demarche((UUID) r[0], (String) r[1], (String) r[2],
                        (UUID) r[3], (String) r[4], (int) r[5], (int) r[6], (BigDecimal) r[7],
                        (boolean) r[8], (long) r[9], Objects.toString(r[10], ""), Objects.toString(r[11], "")))
                .toList();
    }

    public void enregistrerAnnexe(Annexe a) {
        String nom = texte(a.nom(), 160);
        String rue = texte(a.rue(), 255);
        String ville = texte(a.ville(), 100);
        String postal = texte(a.postal(), 10);
        if (a.id() == null) {
            modifier("""
                    insert into annexe(id, code, nom, rue, ville, code_postal)
                    values (?1, ?2, ?3, ?4, ?5, ?6) on conflict do nothing
                    """, UUID.randomUUID(), code(a.code()), nom, rue, ville, postal);
        } else {
            modifier("""
                    update annexe set nom=?1, rue=?2, ville=?3, code_postal=?4, version=version+1
                    where id=?5 and version=?6 and code=?7
                    """, nom, rue, ville, postal, a.id(), a.version(), code(a.code()));
        }
    }

    public void enregistrerService(Service s) {
        String nom = texte(s.nom(), 160);
        if (s.id() == null) {
            modifier("insert into service(code, nom) values (?1, ?2) on conflict do nothing", code(s.code()), nom);
        } else {
            modifier("update service set nom=?1, version=version+1 where id=?2 and version=?3 and code=?4",
                    nom, s.id(), s.version(), code(s.code()));
        }
    }

    public void basculerAnnexe(UUID id, long version) {
        modifier("update annexe set active=not active, version=version+1 where id=?1 and version=?2", id, version);
    }

    public void basculerService(UUID id, long version) {
        modifier("update service set actif=not actif, version=version+1 where id=?1 and version=?2", id, version);
    }

    public void archiverDemarche(UUID id, long version) {
        modifier("update demarche set active=false, version=version+1 where active and id=?1 and version=?2",
                id, version);
    }

    public void publier(UUID precedente, long version, Publication p) {
        String code = code(p.code());
        String libelle = texte(p.libelle(), 160);
        if (p.jours() < 0 || p.frais() == null || p.frais().signum() < 0 || p.frais().scale() > 2
                || p.frais().scale() < 0 || p.frais().precision() - p.frais().scale() > 10) {
            throw new AdministrationRefusee(400, "Vérifiez le délai et les frais en MAD.");
        }
        Map<String, Boolean> pieces = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        ajouter(pieces, p.obligatoires(), true);
        ajouter(pieces, p.facultatives(), false);
        if (p.service() == null || requete("select id from service where id=?1 and actif for share", p.service())
                .getResultList().isEmpty()) {
            throw new AdministrationRefusee(409, "Choisissez un service actif.");
        }
        int revision = 1;
        if (precedente != null) {
            // Sérialiser les publications et empêcher la réactivation d'une révision dépassée.
            modifier("""
                    update demarche d set active=false, version=version+1
                    where id=?1 and code=?2 and version=?3 and not exists
                    (select 1 from demarche n where n.code=d.code and n.revision>d.revision)
                    """, precedente, code, version);
            revision += (int) requete("select revision from demarche where id=?1", precedente).getSingleResult();
        }
        UUID id = UUID.randomUUID();
        modifier("""
                insert into demarche(id, code, libelle, service_id, revision, delai_jours, frais_mad, active)
                values (?1, ?2, ?3, ?4, ?5, ?6, ?7, true) on conflict do nothing
                """, id, code, libelle, p.service(), revision, p.jours(), p.frais());
        pieces.forEach((nom, obligatoire) -> {
            requete("insert into type_piece(code, libelle) values (?1, ?2) on conflict do nothing",
                    UUID.randomUUID().toString().replace("-", ""), nom).executeUpdate();
            modifier("""
                    insert into exigence_piece(demarche_id, type_piece_id, obligatoire)
                    select ?1, id, ?2 from type_piece where lower(libelle)=lower(?3)
                    """, id, obligatoire, nom);
        });
    }

    private static void ajouter(Map<String, Boolean> pieces, String lignes, boolean obligatoire) {
        if (lignes == null) return;
        lignes.lines().map(String::strip).filter(n -> !n.isEmpty()).forEach(n -> {
            if (pieces.put(texte(n, 160), obligatoire) != null || pieces.size() > 50) {
                throw new AdministrationRefusee(400, "Indiquez au plus 50 pièces distinctes.");
            }
        });
    }

    private static String code(String valeur) {
        String code = texte(valeur, 32).toUpperCase(Locale.ROOT);
        if (!code.matches("[A-Z0-9][A-Z0-9_-]{0,31}")) {
            throw new AdministrationRefusee(400, "Code invalide. Utilisez des lettres, chiffres, - ou _.");
        }
        return code;
    }

    private static String texte(String valeur, int max) {
        if (valeur == null || valeur.isBlank() || valeur.length() > max || valeur.chars().anyMatch(Character::isISOControl)) {
            throw new AdministrationRefusee(400, "Vérifiez les champs obligatoires et leur longueur.");
        }
        return valeur.strip();
    }

    @SuppressWarnings("unchecked")
    private List<Object[]> lignes(String sql) {
        return em.createNativeQuery(sql).getResultList();
    }

    private Query requete(String sql, Object... valeurs) {
        Query q = em.createNativeQuery(sql);
        for (int i = 0; i < valeurs.length; i++) q.setParameter(i + 1, valeurs[i]);
        return q;
    }

    private void modifier(String sql, Object... valeurs) {
        if (requete(sql, valeurs).executeUpdate() != 1) throw conflit();
    }
}
