package ma.municity.audit;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDate;
import java.util.List;

@Stateless
@RolesAllowed("ADMIN")
public class LectureAudit {
    public record Filtre(String acteur,String entite,String reference,LocalDate debut,LocalDate fin) {}
    public record Ligne(long id,String date,String acteur,String action,String entite,String reference,
                        String ip,String resultat,String correlation) {}
    @PersistenceContext(unitName="municity")
    EntityManager em;
    @EJB
    EcritureAudit journal;

    public List<Ligne> page(Filtre f,long avant,int limite) {
        if (avant<0 || limite<1 || limite>501) throw new IllegalArgumentException();
        List<?> lignes=em.createNativeQuery("""
                select id,to_char(horodatage at time zone 'Africa/Casablanca','YYYY-MM-DD HH24:MI:SS'),
                       acteur_sub,action,type_entite,reference_entite,coalesce(ip,'-'),resultat,correlation_id
                from page_audit(?1,?2,?3,?4,cast(?5 as date),cast(?6 as date),?7) order by id desc
                """).setParameter(1,avant).setParameter(2,f.acteur()).setParameter(3,f.entite())
                .setParameter(4,f.reference()).setParameter(5,f.debut()).setParameter(6,f.fin())
                .setParameter(7,limite).getResultList();
        return lignes.stream().map(r -> (Object[])r).map(r -> new Ligne(((Number)r[0]).longValue(),
                (String)r[1],(String)r[2],(String)r[3],(String)r[4],(String)r[5],(String)r[6],
                (String)r[7],(String)r[8])).toList();
    }

    public void noter(boolean export) {
        journal.tracer(export ? "EXPORT_CSV" : "CONSULTATION","journal",List.of("audit"),"OK");
    }
}
