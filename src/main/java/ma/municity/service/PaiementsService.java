package ma.municity.service;

import jakarta.annotation.Resource;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.SessionContext;
import jakarta.ejb.Stateless;
import jakarta.inject.Inject;
import jakarta.json.Json;
import jakarta.json.JsonObject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import ma.municity.config.Correlation;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Stateless
@RolesAllowed("PAYMENT_SERVICE")
public class PaiementsService {
    @PersistenceContext(unitName="municity")
    EntityManager em;
    @Resource
    SessionContext contexte;
    @Inject
    Correlation correlation;

    @Inject
    ClientPasserelle client;

    // L'identité provient exclusivement de la session du portail.
    @RolesAllowed("CITOYEN")
    public boolean actualiser(String ip) {
        var ids=em.createNativeQuery("select id from citoyen where sub_keycloak=?1")
                .setParameter(1,contexte.getCallerPrincipal().getName()).getResultList();
        if (ids.size()!=1) return false;
        String citoyen=ids.getFirst().toString();
        jakarta.json.JsonArray donnees;
        try {
            donnees=client.consulter("payments?citizenId="+citoyen,correlation.id()).asJsonArray();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (java.io.IOException | RuntimeException e) {
            return false;
        }
        var connus=new java.util.HashMap<String,String>();
        for (Object ligne : em.createNativeQuery(
                "select paiement_id,statut from historique_paiement where citoyen_id=?1")
                .setParameter(1,ids.getFirst()).getResultList()) {
            Object[] valeurs=(Object[])ligne;
            connus.put((String)valeurs[0],(String)valeurs[1]);
        }
        boolean complet=true;
        for (var valeur : donnees) {
            if (!(valeur instanceof JsonObject dto) || !citoyen.equals(dto.getString("citizenId",null)))
                return false;
            String id=dto.getString("paymentId","");
            if (!id.matches("[a-zA-Z0-9_:-]{1,128}")) return false;
            String statut=dto.getString("status","");
            if (statut.equals(connus.get(id))) continue;
            if ("REFUNDED".equals(statut))
                dto=Json.createObjectBuilder(dto).addNull("receiptNumber").addNull("paidAt").build();
            if (recevoir(id,dto,ip)!=204) complet=false;
        }
        return complet;
    }

    private void tracer(String ref,String ip,String action,String resultat) {
        em.createNativeQuery("""
                insert into journal_audit(acteur_sub,action,type_entite,reference_entite,ip,resultat,correlation_id)
                values (?1,?2,'paiement',?3,?4,?5,?6)
                """).setParameter(1,contexte.getCallerPrincipal().getName()).setParameter(2,action)
                .setParameter(3,ref).setParameter(4,ip).setParameter(5,resultat)
                .setParameter(6,correlation.id()).executeUpdate();
    }

    public JsonObject montant(String ref,String ip) {
        List<?> lignes=em.createNativeQuery("""
                select d.citoyen_id,d.frais_mad from demande d where d.numero=?1
                  and d.statut not in ('ANNULEE','REFUSEE','BROUILLON')
                """).setParameter(1,ref).getResultList();
        tracer(ref,ip,"MONTANT",lignes.isEmpty() ? "ABSENT" : "OK");
        if (lignes.isEmpty()) return null;
        Object[] r=(Object[])lignes.getFirst();
        return Json.createObjectBuilder().add("referenceId",ref).add("citizenId",r[0].toString())
                .add("amount",(BigDecimal)r[1]).add("currency","MAD").build();
    }

    // Projection idempotente du DTO B02. Aucun appel à la création d'un paiement.
    public int recevoir(String id,JsonObject dto,String ip) {
        String ref,etat,quittance;
        UUID citoyen;
        BigDecimal montant;
        OffsetDateTime date;
        try {
            ref=dto.getString("referenceId");
            etat=dto.getString("status");
            citoyen=UUID.fromString(dto.getString("citizenId"));
            montant=dto.getJsonNumber("amount").bigDecimalValue().setScale(2);
            boolean paye="PAID".equals(etat);
            quittance=paye ? dto.getString("receiptNumber") : null;
            date=paye ? OffsetDateTime.parse(dto.getString("paidAt")) : null;
            if (!id.equals(dto.getString("paymentId")) || !"MAD".equals(dto.getString("currency"))
                    || !List.of("CASH","CARD_SIMULATED","MOBILE_SIMULATED").contains(dto.getString("method"))
                    || !List.of("PAID","PENDING","EN_ATTENTE_REGISTRE_NATIONAL","FAILED","REFUNDED").contains(etat)
                    || montant.signum()<=0 || montant.precision()>12 || ref.isBlank() || ref.length()>128
                    || (paye && (quittance.isBlank() || quittance.length()>128))
                    || (!paye && !(dto.isNull("receiptNumber") && dto.isNull("paidAt")))) return 400;
        } catch (IllegalArgumentException | ArithmeticException | ClassCastException | NullPointerException
                 | java.time.DateTimeException e) {
            return 400;
        }
        int n=em.createNativeQuery("""
                insert into historique_paiement as p(paiement_id,citoyen_id,reference_id,montant,statut,quittance,paye_le)
                select ?1,u.id,?3,?4,?5,cast(?6 as text),cast(?7 as timestamptz)
                from citoyen u where u.id=?2
                and not exists (select 1 from demande d where d.numero=?3 and d.citoyen_id<>u.id)
                on conflict (paiement_id) do update set statut=excluded.statut,montant=excluded.montant,
                    quittance=excluded.quittance,paye_le=excluded.paye_le,
                    recu_le=case when p.statut=excluded.statut then p.recu_le else clock_timestamp() end
                where p.citoyen_id=excluded.citoyen_id and p.reference_id=excluded.reference_id and (
                    p.statut in ('PENDING','EN_ATTENTE_REGISTRE_NATIONAL')
                    or (p.statut='PAID' and excluded.statut='REFUNDED' and p.montant=excluded.montant)
                    or (p.statut=excluded.statut and p.montant=excluded.montant
                        and p.quittance is not distinct from excluded.quittance
                        and p.paye_le is not distinct from excluded.paye_le))
                """).setParameter(1,id).setParameter(2,citoyen).setParameter(3,ref).setParameter(4,montant)
                .setParameter(5,etat).setParameter(6,quittance).setParameter(7,date).executeUpdate();
        tracer(id,ip,"SUIVI_PAIEMENT",n==1 ? "OK" : "CONFLIT");
        return n==1 ? 204 : 409;
    }
}
