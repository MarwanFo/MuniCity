package ma.municity.service;

import jakarta.annotation.Resource;
import jakarta.annotation.security.DeclareRoles;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.SessionContext;
import jakarta.ejb.Stateless;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import ma.municity.config.Correlation;

import java.util.List;
import java.util.UUID;

@Stateless
@DeclareRoles({"RESPONSABLE_SERVICE","INSTRUCTEUR","CITOYEN","ADMIN","REGISSEUR"})
@RolesAllowed({"RESPONSABLE_SERVICE","INSTRUCTEUR","CITOYEN"})
public class DecisionService {
    public record Resultat(int statut, String cle) {}
    public record Ligne(String numero, String libelle, String choix, String motif, boolean attente, boolean libre) {}
    public record Mandat(UUID id, String nom, String fin, boolean offre) {}

    @PersistenceContext(unitName="municity")
    EntityManager em;
    @Resource
    SessionContext contexte;
    @Inject
    Correlation correlation;
    @Inject
    ControleFiscal fiscal;

    private Query sql(String texte, Object... valeurs) {
        Query q = em.createNativeQuery(texte);
        for (int i=0; i<valeurs.length; i++) q.setParameter(i+1,valeurs[i]);
        return q;
    }

    private String sujet() {
        return contexte.getCallerPrincipal().getName();
    }

    private boolean role(String nom) {
        return contexte.isCallerInRole(nom) && !contexte.isCallerInRole("ADMIN")
                && !contexte.isCallerInRole("REGISSEUR");
    }

    private Resultat trace(String action, String ref, String ip, int statut, String cle) {
        sql("""
                insert into journal_audit(acteur_sub,action,type_entite,reference_entite,ip,resultat,correlation_id)
                values (?1,?2,?3,?4,?5,?6,?7)
                """,sujet(),action,action.equals("SIGNATURE") || action.equals("RATTACHEMENT") ? "demande" : "delegation",
                ref,ip,cle,correlation.id()).executeUpdate();
        return new Resultat(statut,cle);
    }

    public Resultat inviter(String destinataire, int jours, String ip) {
        if (!role("RESPONSABLE_SERVICE")) return trace("INVITATION","-",ip,403,"interdit");
        if (jours<1 || jours>30 || destinataire==null || destinataire.isBlank())
            return trace("INVITATION","-",ip,400,"invalide");
        UUID id = UUID.randomUUID();
        int n = sql("""
                insert into offre_delegation(id,responsable_id,instructeur_id,service_id,jours)
                select ?1,r.id,i.id,r.service_id,?2 from agent r
                join agent i on i.service_id=r.service_id and r.annexe_id=i.annexe_id
                join service s on s.id=r.service_id and s.actif
                where r.sub_keycloak=?3 and i.sub_keycloak=?4 and i.actif and r.actif and r.id<>i.id
                  and not exists (select 1 from delegation_valide g
                                  where g.responsable_id=r.id and g.instructeur_id=i.id)
                on conflict (responsable_id,instructeur_id) do update
                set id=excluded.id,service_id=excluded.service_id,jours=excluded.jours,cree_le=excluded.cree_le
                where offre_delegation.cree_le+interval '1 day'<=clock_timestamp()
                """,id,jours,sujet(),destinataire.strip()).executeUpdate();
        return n==1 ? trace("INVITATION",id.toString(),ip,200,"invite")
                : trace("INVITATION","-",ip,409,"indisponible");
    }

    public Resultat accepter(UUID id, String ip) {
        if (!role("INSTRUCTEUR")) return trace("ATTRIBUTION",id.toString(),ip,403,"interdit");
        // Un seul instant de référence pour les deux bornes de la contrainte V7.
        int n = sql("""
                with instant as (select clock_timestamp() t)
                insert into delegation(id,responsable_id,instructeur_id,service_id,debut,fin_exclusive)
                select o.id,r.id,i.id,o.service_id,t,t+o.jours*interval '1 day'
                from offre_delegation o join agent r on r.id=o.responsable_id
                join agent i on i.id=o.instructeur_id join service s on s.id=o.service_id
                cross join instant
                where o.id=?1 and i.sub_keycloak=?2 and i.actif and r.actif and s.actif
                  and i.service_id=o.service_id and r.service_id=o.service_id and i.annexe_id=r.annexe_id
                  and t<o.cree_le+interval '1 day'
                for update of o on conflict do nothing
                """,id,sujet()).executeUpdate();
        if (n!=1) return trace("ATTRIBUTION",id.toString(),ip,403,"interdit");
        sql("delete from offre_delegation where id=?1",id).executeUpdate();
        return trace("ATTRIBUTION",id.toString(),ip,200,"active");
    }

    public Resultat revoquer(UUID id, String ip) {
        if (!role("RESPONSABLE_SERVICE")) return trace("REVOCATION",id.toString(),ip,403,"interdit");
        int n = sql("""
                delete from offre_delegation o using agent a
                where o.id=?1 and a.id=o.responsable_id and a.sub_keycloak=?2 and a.actif
                """,id,sujet()).executeUpdate();
        if (n==0) n = sql("""
                update delegation g set revoquee_le=clock_timestamp() from agent a
                where g.id=?1 and a.id=g.responsable_id and a.sub_keycloak=?2 and a.actif
                  and g.revoquee_le is null and g.fin_exclusive>clock_timestamp()
                """,id,sujet()).executeUpdate();
        return n==1 ? trace("REVOCATION",id.toString(),ip,200,"revoque")
                : trace("REVOCATION",id.toString(),ip,403,"interdit");
    }

    public List<Mandat> mandats() {
        boolean chef = role("RESPONSABLE_SERVICE");
        if (!chef && !role("INSTRUCTEUR")) return List.of();
        List<?> lignes = sql("""
                select g.id,case when ?1 then i.nom else r.nom end,g.fin,g.offre
                from (
                    select id,responsable_id,instructeur_id,service_id,
                        to_char(fin_exclusive at time zone 'Africa/Casablanca','DD/MM/YYYY HH24:MI') fin,false offre
                    from delegation_valide
                    union all
                    select id,responsable_id,instructeur_id,service_id,cast(jours as text),true
                    from offre_delegation where cree_le+interval '1 day'>clock_timestamp()
                ) g join agent r on r.id=g.responsable_id join agent i on i.id=g.instructeur_id
                where (case when ?1 then r.sub_keycloak else i.sub_keycloak end)=?2
                  and r.actif and i.actif and r.service_id=g.service_id and i.service_id=g.service_id
                  and r.annexe_id=i.annexe_id
                """,chef,sujet()).getResultList();
        return lignes.stream().map(row -> (Object[]) row)
                .map(r -> new Mandat((UUID)r[0],(String)r[1],(String)r[2],(boolean)r[3])).toList();
    }

    private static final String PERIMETRE = """
            from demande d join demarche m on m.id=d.demarche_id
            join service s on s.id=m.service_id and s.actif
            join agent a on a.service_id=m.service_id and a.annexe_id=d.annexe_id and a.actif
            left join lateral (
                select v.id from delegation_valide v where v.responsable_id=d.responsable_id
                  and v.instructeur_id=a.id and v.service_id=m.service_id
                order by v.fin_exclusive desc limit 1
            ) g on true
            left join proposition p on p.demande_id=d.id
            where a.sub_keycloak=?1 and ((?2 and (d.responsable_id=a.id or d.responsable_id is null))
                 or (?3 and g.id is not null))
            """;

    public List<Ligne> dossiers() {
        List<?> lignes;
        if (role("CITOYEN")) {
            lignes = sql("""
                    select d.numero,m.libelle,x.nature,x.motif,false,false from decision x
                    join demande d on d.id=x.demande_id join demarche m on m.id=d.demarche_id
                    join citoyen u on u.id=d.citoyen_id where u.sub_keycloak=?1 order by x.signee_le desc
                    """,sujet()).getResultList();
        } else {
            lignes = sql("""
                    select d.numero,m.libelle,p.choix,p.motif,d.attente_fiscale_depuis is not null,d.responsable_id is null
                    """ + PERIMETRE + """
                    and d.statut in ('EN_INSTRUCTION','EN_COURS','SOUS_RESERVE') and p.demande_id is not null
                    order by d.echeance nulls last,d.numero
                    """,sujet(),role("RESPONSABLE_SERVICE"),role("INSTRUCTEUR")).getResultList();
        }
        return lignes.stream().map(row -> (Object[])row)
                .map(r -> new Ligne((String)r[0],(String)r[1],(String)r[2],(String)r[3],(boolean)r[4],(boolean)r[5])).toList();
    }

    // F-07 dépose sans désigner de responsable. Un mandat ne couvre jamais un dossier sans titulaire.
    public Resultat rattacher(String numero, String ip) {
        if (numero==null || !numero.matches("[A-Za-z0-9_-]{1,64}"))
            return trace("RATTACHEMENT","-",ip,400,"invalide");
        if (!role("RESPONSABLE_SERVICE")) return trace("RATTACHEMENT",numero,ip,403,"interdit");
        int n = sql("""
                update demande d set responsable_id=a.id,version=d.version+1
                from agent a join service s on s.id=a.service_id and s.actif
                join demarche m on m.service_id=s.id
                where d.numero=?1 and a.sub_keycloak=?2 and a.actif and d.responsable_id is null
                  and d.annexe_id=a.annexe_id and d.demarche_id=m.id
                  and d.statut in ('EN_INSTRUCTION','EN_COURS','SOUS_RESERVE')
                  and exists (select 1 from proposition p where p.demande_id=d.id)
                """,numero,sujet()).executeUpdate();
        return n==1 ? trace("RATTACHEMENT",numero,ip,200,"rattache")
                : trace("RATTACHEMENT",numero,ip,403,"interdit");
    }

    public Resultat signer(String numero, String nature, String motif, String ip) {
        if (numero==null || !numero.matches("[A-Za-z0-9_-]{1,64}"))
            return trace("SIGNATURE","-",ip,400,"invalide");
        boolean chef = role("RESPONSABLE_SERVICE");
        boolean instructeur = role("INSTRUCTEUR");
        if ((!chef && !instructeur) || role("CITOYEN"))
            return trace("SIGNATURE",numero,ip,403,"interdit");
        motif = motif==null ? "" : motif.strip();
        if (nature==null || !List.of("ACCORD","REFUS","COMPLEMENT").contains(nature)
                || motif.length()>2000 || (!nature.equals("ACCORD") && motif.isEmpty()))
            return trace("SIGNATURE",numero,ip,400,"invalide");
        List<?> lignes = sql("""
                select d.id,d.citoyen_id,d.statut,m.commerciale,a.id,d.responsable_id,g.id,p.demande_id
                """ + PERIMETRE + " and d.numero=?4 for update of d for share of a,m,s",
                sujet(),chef,instructeur,numero).getResultList();
        if (lignes.isEmpty()) return trace("SIGNATURE",numero,ip,403,"interdit");
        Object[] r = (Object[])lignes.getFirst();
        UUID dossier = (UUID)r[0];
        UUID agent = (UUID)r[4];
        UUID delegation = chef && (r[5]==null || agent.equals(r[5])) ? null : (UUID)r[6];
        if (r[7]==null || !List.of("EN_INSTRUCTION","EN_COURS","SOUS_RESERVE").contains(r[2]))
            return trace("SIGNATURE",numero,ip,409,"ferme");
        if (nature.equals("ACCORD")) {
            if (r[3]==null) return trace("SIGNATURE",numero,ip,409,"classification");
            if (Boolean.TRUE.equals(r[3])) {
                var etat = fiscal.verifier((UUID)r[1],correlation.id());
                if (etat==null || etat==ControleFiscal.Etat.INDISPONIBLE) {
                    sql("""
                            update demande set attente_fiscale_depuis=coalesce(attente_fiscale_depuis,clock_timestamp()),
                            version=version+1 where id=?1
                            """,dossier).executeUpdate();
                    return trace("SIGNATURE",numero,ip,503,"attente");
                }
                if (etat==ControleFiscal.Etat.BLOQUE) {
                    sql("update demande set attente_fiscale_depuis=null,version=version+1 where id=?1 and attente_fiscale_depuis is not null",
                            dossier).executeUpdate();
                    return trace("SIGNATURE",numero,ip,409,"bloque");
                }
            }
        }
        // Le contrôle fiscal peut avoir duré au-delà du mandat. Verrouiller et revérifier à la signature.
        if (delegation!=null && sql("select id from delegation where id=?1 for update",delegation)
                .getResultList().isEmpty()) return trace("SIGNATURE",numero,ip,403,"interdit");
        UUID decision = UUID.randomUUID();
        int n = sql("""
                with instant as (select clock_timestamp() t)
                insert into decision(id,demande_id,signataire_id,delegation_id,nature,motif,signee_le)
                select ?1,?2,?3,cast(?4 as uuid),?5,nullif(?6,''),t from instant
                where cast(?4 as uuid) is null or exists (
                    select 1 from delegation_valide g where g.id=cast(?4 as uuid)
                    and g.instructeur_id=?3 and t>=g.debut and t<g.fin_exclusive)
                """,decision,dossier,agent,delegation,nature,motif).executeUpdate();
        if (n!=1) return trace("SIGNATURE",numero,ip,403,"interdit");
        String statut = switch (nature) {
            case "ACCORD" -> "ACCORDEE";
            case "REFUS" -> "REFUSEE";
            default -> "EN_ATTENTE_COMPLEMENT";
        };
        sql("""
                update demande set statut=?1,responsable_id=coalesce(responsable_id,?2),
                    attente_fiscale_depuis=null,version=version+1 where id=?3
                """,statut,agent,dossier).executeUpdate();
        publier(decision);
        return trace("SIGNATURE",numero,ip,200,"signe");
    }

    private void publier(UUID decision) {
        UUID evenement = UUID.randomUUID();
        sql("""
                insert into evenement_sortant(id,type,contenu_json)
                select cast(?1 as uuid),'DecisionIssued',jsonb_build_object(
                   'version',1,'type','DecisionIssued','eventId',cast(?1 as text),
                   'occurredAt',to_char(x.signee_le at time zone 'UTC','YYYY-MM-DD"T"HH24:MI:SS.US"Z"'),
                   'correlationId',cast(?2 as text),'citizenId',u.id,'recipientEmail',u.email,
                   'applicationId',d.id,'decisionId',x.id,'outcome',case x.nature
                     when 'ACCORD' then 'APPROVED' when 'REFUS' then 'REJECTED'
                     else 'MORE_INFORMATION_REQUIRED' end)
                from decision x join demande d on d.id=x.demande_id join citoyen u on u.id=d.citoyen_id
                where x.id=?3
                """,evenement,correlation.id(),decision).executeUpdate();
    }
}
