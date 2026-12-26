package ma.municity.service;

import jakarta.annotation.Resource;
import jakarta.annotation.security.DeclareRoles;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.ApplicationException;
import jakarta.ejb.SessionContext;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import ma.municity.model.DossierInstruction;

import java.util.List;
import java.util.Set;
import java.util.UUID;

@Stateless
@RolesAllowed("INSTRUCTEUR")
@DeclareRoles({"INSTRUCTEUR","AGENT_GUICHET","ADMIN","REGISSEUR"})
public class InstructionService {
    @PersistenceContext(unitName = "municity")
    EntityManager em;
    @Resource
    SessionContext contexte;

    @ApplicationException(rollback = true)
    public static class Refus extends RuntimeException {
        public final int statut;
        public Refus(int statut, String cle) {
            super(cle);
            this.statut = statut;
        }
    }

    private Query sql(String texte, Object... params) {
        Query requete = em.createNativeQuery(texte);
        for (int i=0; i<params.length; i++) requete.setParameter(i+1, params[i]);
        return requete;
    }

    private String identite(String role) {
        var p = contexte.getCallerPrincipal();
        if (p == null || !contexte.isCallerInRole(role) || contexte.isCallerInRole("ADMIN")
                || contexte.isCallerInRole("REGISSEUR")) throw new Refus(403, "interdit");
        return p.getName();
    }

    private record Cible(UUID dossier, UUID agent) {}

    public List<?> mesDossiers() {
        return sql("""
                select d.numero, m.libelle, s.code, v.contenu, p.choix, p.motif
                from demande d join demarche m on m.id=d.demarche_id
                join affectation f on f.demande_id=d.id
                join agent a on a.id=f.instructeur_id and a.service_id=m.service_id and a.annexe_id=d.annexe_id
                left join avis_service v on v.demande_id=d.id
                left join service s on s.id=v.service_id
                left join proposition p on p.demande_id=d.id
                where a.sub_keycloak=?1 and a.actif and f.fin is null and f.debut<=clock_timestamp()
                  and en_instruction(d.statut)
                order by d.numero,v.saisi_le
                """, identite("INSTRUCTEUR")).getResultList();
    }

    private Cible cible(String numero) {
        List<?> lignes = sql("""
                select d.id, a.id from demande d join demarche m on m.id=d.demarche_id
                join agent a on a.annexe_id=d.annexe_id and a.service_id=m.service_id
                where a.sub_keycloak=?1 and a.actif and d.numero=?2
                  and d.statut in ('DEPOSEE','EN_COURS','EN_INSTRUCTION','SOUS_RESERVE')
                """, identite("INSTRUCTEUR"), numero).getResultList();
        if (lignes.isEmpty()) throw new Refus(403,"interdit");
        Object[] ligne = (Object[]) lignes.getFirst();
        return new Cible((UUID) ligne[0], (UUID) ligne[1]);
    }

    public void prendre(String numero) {
        Cible c = cible(numero);
        var dossier = em.find(DossierInstruction.class, c.dossier(), LockModeType.PESSIMISTIC_WRITE);
        // Après attente, relire les droits, la charge et l'affectation dans la transaction courante.
        if (dossier == null || !c.equals(cible(numero))) throw new Refus(403,"interdit");
        if (!sql("select 1 from affectation where demande_id=?1 and fin is null", c.dossier())
                .getResultList().isEmpty()) throw new Refus(409,"pris");
        sql("select id from agent where id=?1 for update",c.agent()).getSingleResult();
        Number charge = (Number) sql("""
                select count(*) from affectation a join demande d on d.id=a.demande_id
                where a.instructeur_id=?1 and a.fin is null and en_instruction(d.statut)
                """, c.agent()).getSingleResult();
        if (charge.intValue() >= 40) throw new Refus(409,"quota");
        sql("insert into affectation(demande_id,instructeur_id,debut) values (?1,?2,clock_timestamp())",
                c.dossier(),c.agent()).executeUpdate();
        dossier.commencer();
    }

    private Cible verrouiller(String numero) {
        Cible c = cible(numero);
        if (sql("""
                select d.id from demande d join affectation a on a.demande_id=d.id
                where d.id=?1 and a.instructeur_id=?2 and a.fin is null and a.debut<=clock_timestamp()
                  and d.statut in ('DEPOSEE','EN_COURS','EN_INSTRUCTION','SOUS_RESERVE')
                for update of d,a
                """, c.dossier(),c.agent()).getResultList().isEmpty()) throw new Refus(403,"interdit");
        if (!sql("select 1 from proposition where demande_id=?1",c.dossier()).getResultList().isEmpty())
            throw new Refus(409,"termine");
        return c;
    }

    private String verifier(String texte) {
        if (texte == null || texte.isBlank() || texte.length()>2000) throw new Refus(400,"invalide");
        return texte.strip();
    }

    public void avis(String numero, String service, String contenu) {
        Cible c = verrouiller(numero);
        int n = sql("""
                insert into avis_service(demande_id,service_id,saisi_par,contenu)
                select ?1,id,?2,?3 from service where actif and code=?4
                """, c.dossier(),c.agent(),verifier(contenu),service).executeUpdate();
        if (n != 1) throw new Refus(400,"invalide");
    }

    public void proposer(String numero, String choix, String motif) {
        Cible c = verrouiller(numero);
        if (choix == null || !Set.of("ACCORD","REFUS","COMPLEMENT").contains(choix))
            throw new Refus(400,"invalide");
        sql("insert into proposition(demande_id,auteur_id,choix,motif) values (?1,?2,?3,?4)",
                c.dossier(),c.agent(),choix,verifier(motif)).executeUpdate();
    }

    @RolesAllowed("AGENT_GUICHET")
    public void absence(UUID reservation) {
        String sub = identite("AGENT_GUICHET");
        if (sql("""
                select u.id from citoyen u join rendez_vous r on r.citoyen_id=u.id
                join creneau c on c.id=r.creneau_id join agent a on a.annexe_id=c.annexe_id
                where r.id=?1 and a.sub_keycloak=?2 and a.actif and c.fin<=clock_timestamp()
                for update of u
                """,reservation,sub).getResultList().isEmpty()) throw new Refus(403,"interdit");
        if (sql("""
                update rendez_vous r set absence_par=a.id,version=r.version+1
                from agent a join creneau c on c.annexe_id=a.annexe_id
                where r.id=?1 and r.creneau_id=c.id and a.sub_keycloak=?2 and a.actif
                and c.fin<=clock_timestamp() and r.statut='CONFIRME' and r.absence_par is null
                """,reservation,sub).executeUpdate()!=1) throw new Refus(409,"absenceRefusee");
    }
}
