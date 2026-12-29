package ma.municity.service;

import jakarta.annotation.Resource;
import jakarta.annotation.security.DeclareRoles;
import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.SessionContext;
import jakarta.ejb.Stateless;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import ma.municity.config.Correlation;

import java.math.BigDecimal;
import java.net.URI;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Objects;
import java.util.List;
import java.util.UUID;

@Stateless
@DeclareRoles({"CITOYEN","AGENT_GUICHET","REGISSEUR","ADMIN"})
@RolesAllowed({"CITOYEN","AGENT_GUICHET"})
public class ParcoursService {
    public record Ligne(String date,String categorie,String reference,String detail,String etat,
                        BigDecimal montant,String quittance,UUID document,UUID codeVerification) {}
    public record Dossier(String numero,String libelle,UUID document) {}
    public record Fichier(String numero,byte[] contenu) {
        public Fichier {
            contenu = contenu.clone();
        }

        @Override public byte[] contenu() { return contenu.clone(); }

        @Override public boolean equals(Object objet) {
            return objet instanceof Fichier autre && Objects.equals(numero, autre.numero)
                    && Arrays.equals(contenu, autre.contenu);
        }

        @Override public int hashCode() {
            return 31 * Objects.hash(numero) + Arrays.hashCode(contenu);
        }

        @Override public String toString() {
            return "Fichier[" + numero + ", " + contenu.length + " octets]";
        }
    }
    public record Verification(String numero,String date) {}

    @PersistenceContext(unitName="municity")
    EntityManager em;
    @Resource
    SessionContext contexte;
    @Inject
    StockagePieces stockage;
    @Inject
    Correlation correlation;
    String base=System.getenv("MUNICITY_PUBLIC_URL");

    private Query sql(String texte,Object... valeurs) {
        Query q=em.createNativeQuery(texte);
        for (int i=0;i<valeurs.length;i++) q.setParameter(i+1,valeurs[i]);
        return q;
    }

    private String sujet() { return contexte.getCallerPrincipal().getName(); }

    private boolean role(String nom) {
        return contexte.isCallerInRole(nom) && !contexte.isCallerInRole("REGISSEUR")
                && !contexte.isCallerInRole("ADMIN");
    }

    private void audit(String action,String ref,String ip,boolean ok) {
        sql("""
                insert into journal_audit(acteur_sub,action,type_entite,reference_entite,ip,resultat,correlation_id)
                values (?1,?2,?3,?4,?5,?6,?7)
                """,action.equals("VERIFIER") ? "PUBLIC" : sujet(),action,
                action.equals("HISTORIQUE") ? "citoyen" : "document",ref,ip,
                ok ? "OK" : "REFUS",correlation.id()).executeUpdate();
    }

    @RolesAllowed("CITOYEN")
    public List<Ligne> historique(String ip) {
        if (!role("CITOYEN")) return List.of();
        List<?> lignes=sql("""
                select to_char(p.instant at time zone 'Africa/Casablanca','DD/MM/YYYY HH24:MI'),
                       p.categorie,p.reference,p.detail,p.etat,p.montant,p.quittance,p.document_id,f.reference_qr
                from parcours_citoyen p join citoyen c on c.id=p.citoyen_id
                left join document_delivre f on f.id=p.document_id
                where c.sub_keycloak=?1 order by p.instant desc,p.categorie,p.source_id,p.detail
                """,sujet()).getResultList();
        audit("HISTORIQUE","personnel",ip,true);
        return lignes.stream().map(x -> (Object[])x).map(r -> new Ligne((String)r[0],(String)r[1],
                (String)r[2],(String)r[3],(String)r[4],(BigDecimal)r[5],(String)r[6],(UUID)r[7],(UUID)r[8])).toList();
    }

    private static final String GUICHET = """
            from demande d join decision x on x.demande_id=d.id and x.nature='ACCORD'
            join demarche m on m.id=d.demarche_id join annexe a on a.id=d.annexe_id
            join agent g on g.annexe_id=d.annexe_id and g.actif
            join agent signataire on signataire.id=x.signataire_id
            join citoyen c on c.id=d.citoyen_id
            left join document_delivre f on f.decision_id=x.id
            where g.sub_keycloak=?1 and d.statut='ACCORDEE'
            """;

    @RolesAllowed("AGENT_GUICHET")
    public List<Dossier> guichet(String ip) {
        if (!role("AGENT_GUICHET")) return List.of();
        List<?> lignes=sql("select d.numero,m.libelle,f.id "+GUICHET+" order by x.signee_le desc",sujet())
                .getResultList();
        audit("GUICHET","annexe",ip,true);
        return lignes.stream().map(x -> (Object[])x)
                .map(r -> new Dossier((String)r[0],(String)r[1],(UUID)r[2])).toList();
    }

    private String lien(UUID code) {
        if (base!=null && base.length()<=300) {
            URI uri;
            try {
                uri=URI.create(base);
            } catch (IllegalArgumentException e) {
                throw new PieceRefusee(503,"URL publique invalide.");
            }
            if (uri.getHost()!=null && uri.getUserInfo()==null && uri.getQuery()==null && uri.getFragment()==null
                    && ("https".equals(uri.getScheme()) || ("http".equals(uri.getScheme())
                    && List.of("localhost","127.0.0.1").contains(uri.getHost()))))
                return base.replaceFirst("/+$","")+"/verifier?code="+code;
        }
        throw new PieceRefusee(503,"URL publique manquante ou invalide.");
    }

    @RolesAllowed("AGENT_GUICHET")
    public UUID delivrer(String numero,String ip) {
        if (!role("AGENT_GUICHET")) return null;
        List<?> lignes=sql("""
                select x.id,m.libelle,c.prenom||' '||c.nom,a.nom,signataire.nom,
                       to_char(x.signee_le at time zone 'Africa/Casablanca','DD/MM/YYYY HH24:MI')
                """+GUICHET+" and d.numero=?2 for update of d,x",sujet(),numero).getResultList();
        if (lignes.isEmpty()) {
            audit("DELIVRER",numero,ip,false);
            return null;
        }
        Object[] r=(Object[])lignes.getFirst();
        // Relire après acquisition du verrou pour un double clic ou deux guichets concurrents.
        List<?> existants=sql("select id from document_delivre where decision_id=?1",r[0]).getResultList();
        if (!existants.isEmpty()) {
            UUID id=(UUID)existants.getFirst();
            audit("REEDITION",id.toString(),ip,true);
            return id;
        }
        UUID id=UUID.randomUUID(), code=UUID.randomUUID();
        var instant=OffsetDateTime.now(ZoneId.of("Africa/Casablanca"));
        String reference="MC-"+instant.getYear()+"-"+sql("select nextval('numero_document')").getSingleResult();
        var infos=new DocumentPdf.Donnees(reference,instant.format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")),
                (String)r[3],(String)r[2],(String)r[1],numero,(String)r[4],(String)r[5],lien(code));
        byte[] pdf=DocumentPdf.produire(infos);
        UUID cle=stockage.enregistrer(pdf);
        sql("""
                insert into document_delivre(id,decision_id,numero,cle_stockage,taille,reference_qr,emis_le)
                values (?1,?2,?3,?4,?5,?6,?7)
                """,id,r[0],reference,cle,pdf.length,code,instant).executeUpdate();
        audit("DELIVRER",id.toString(),ip,true);
        return id;
    }

    public Fichier telecharger(UUID id,String ip) {
        List<?> lignes=sql("""
                select f.numero,f.cle_stockage,f.taille from document_delivre f
                join decision x on x.id=f.decision_id and x.nature='ACCORD'
                join demande d on d.id=x.demande_id join citoyen c on c.id=d.citoyen_id
                where f.id=?1 and ((?2 and c.sub_keycloak=?3) or (?4 and exists
                  (select 1 from agent a where a.sub_keycloak=?3 and a.actif and a.annexe_id=d.annexe_id)))
                """,id,role("CITOYEN"),sujet(),role("AGENT_GUICHET")).getResultList();
        audit("TELECHARGER",id.toString(),ip,!lignes.isEmpty());
        if (lignes.isEmpty()) return null;
        Object[] r=(Object[])lignes.getFirst();
        return new Fichier((String)r[0],stockage.lire((UUID)r[1],(Integer)r[2]));
    }

    @PermitAll
    public Verification verifier(UUID code,String ip) {
        List<?> lignes=sql("""
                select f.numero,to_char(f.emis_le at time zone 'Africa/Casablanca','DD/MM/YYYY')
                from document_delivre f join decision x on x.id=f.decision_id
                where f.reference_qr=?1 and x.nature='ACCORD'
                """,code).getResultList();
        if (lignes.isEmpty()) {
            audit("VERIFIER","inconnu",ip,false);
            return null;
        }
        Object[] r=(Object[])lignes.getFirst();
        audit("VERIFIER",(String)r[0],ip,true);
        return new Verification((String)r[0],(String)r[1]);
    }
}
