package ma.municity.audit;

import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import jakarta.interceptor.AroundInvoke;
import jakarta.interceptor.AroundTimeout;
import jakarta.interceptor.InvocationContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import ma.municity.dto.ApercuDemande;
import ma.municity.dto.Justificatifs;
import ma.municity.service.ParcoursService;
import ma.municity.service.PieceRefusee;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class IntercepteurAudit {
    @Inject
    Instance<EcritureAudit> journal;
    @Inject
    ContexteAudit contexte;
    @PersistenceContext(unitName="municity")
    EntityManager em;

    // Liaison par défaut dans ejb-jar.xml. Ni le journal ni son lecteur ne se réinterceptent.
    private static final Set<String> SERVICES=Set.of("AccesDemandes","PieceService","ParcoursService",
            "DepotService","InstructionService","DecisionService","CompletudeService","RechercheDossiers",
            "SuiviDelais","MinuteurDelais","PaiementsService");

    @AroundTimeout
    public Object minuterie(InvocationContext invocation) throws Exception {
        return auditer(invocation);
    }

    @AroundInvoke
    public Object auditer(InvocationContext invocation) throws Exception {
        var methode=invocation.getMethod();
        String service=methode.getDeclaringClass().getSimpleName();
        if (!SERVICES.contains(service)) return invocation.proceed();
        String nom=methode.getName();
        String operation=service+"."+nom;
        // La portée locale de set_config évite toute fuite de contexte sur une connexion du pool.
        em.createNativeQuery("""
                select set_config('municity.acteur',?1,true),set_config('municity.ip',?2,true),
                       set_config('municity.correlation',?3,true)
                """).setParameter(1,contexte.acteur()).setParameter(2,contexte.ip())
                .setParameter(3,contexte.correlation()).getSingleResult();
        String type=switch (service) {
            case "PieceService" -> "piece";
            case "ParcoursService" -> "document";
            default -> "demande";
        };
        Object[] args=invocation.getParameters();
        // Ne jamais sérialiser les DTO, contenus, motifs, IP passées en arguments ou codes QR.
        String ref=switch (nom) {
            case "consulter","ouvrir","telecharger","deposer","delivrer","deroger","exigerCompletude",
                 "prendre","avis","proposer","signer","rattacher","montant" ->
                    args.length==0 ? "inconnue" : EcritureAudit.reference(args[0]);
            default -> "liste";
        };
        Object resultat;
        try {
            resultat=invocation.proceed();
        } catch (Exception e) {
            String issue=e instanceof PieceRefusee p && p.statut()>=500 ? "ERREUR"
                    : e.getClass().getSimpleName().contains("Refus") || e instanceof SecurityException
                    ? "REFUS" : "ERREUR";
            trace(operation,type,List.of(ref),issue);
            throw e;
        }
        switch (operation) {
            case "ParcoursService.telecharger","ParcoursService.delivrer","ParcoursService.verifier" -> {
                if (resultat==null) contexte.refuser();
            }
            case "AccesDemandes.consulter" -> trace("CONSULTER","demande",List.of(ref),resultat==null ? "REFUS" : "OK");
            case "PieceService.telecharger" -> trace("TELECHARGER","piece",List.of(ref),"OK");
            case "PieceService.ouvrir" -> {
                var dossier=(Justificatifs.Dossier)resultat;
                trace("CONSULTER","piece",dossier.pieces().stream().map(p->p.id().toString()).toList(),"OK");
            }
            case "ParcoursService.historique" -> {
                List<String> documents=new ArrayList<>(), demandes=new ArrayList<>();
                for (Object objet : (List<?>)resultat) {
                    var ligne=(ParcoursService.Ligne)objet;
                    if (ligne.document()!=null) documents.add(ligne.document().toString());
                    if ("demande".equals(ligne.categorie())) demandes.add(ligne.reference());
                }
                trace("HISTORIQUE","demande",demandes,"OK");
                trace("HISTORIQUE","document",documents,"OK");
            }
            case "ParcoursService.guichet" -> {
                var lignes=((List<?>)resultat).stream().map(ParcoursService.Dossier.class::cast).toList();
                trace("GUICHET","demande",lignes.stream().map(ParcoursService.Dossier::numero).toList(),"OK");
                trace("GUICHET","document",lignes.stream().filter(l->l.document()!=null)
                        .map(l->l.document().toString()).toList(),"OK");
            }
            case "AccesDemandes.liste","RechercheDossiers.rechercher","SuiviDelais.consulter",
                 "InstructionService.mesDossiers","DecisionService.dossiers","CompletudeService.numeros" ->
                    trace("LISTE","demande",numeros(resultat),"OK");
            case "CompletudeService.consulter","CompletudeService.exigerCompletude",
                 "InstructionService.prendre","InstructionService.avis","InstructionService.proposer" ->
                    trace(operation,"demande",List.of(ref),"OK");
            // Les écritures sont tracées par V18. A15 et A16 tracent déjà les signatures,
            // les contrôles publics, les paiements et les téléchargements de documents.
            default -> { }
        }
        return resultat;
    }

    private void trace(String operation,String type,List<String> refs,String issue) {
        if (!refs.isEmpty()) journal.get().tracer(operation,type,refs,issue);
    }

    // Les pages de recherche et d'échéances sont livrées par des branches indépendantes.
    // Ne lire que les accesseurs explicitement prévus, jamais le toString d'un dossier.
    private List<String> numeros(Object resultat) throws ReflectiveOperationException {
        List<?> lignes=resultat instanceof List<?> liste ? liste
                : (List<?>)resultat.getClass().getMethod("lignes").invoke(resultat);
        List<String> refs=new ArrayList<>();
        for (Object ligne:lignes) {
            if (ligne instanceof ApercuDemande d) refs.add(d.numero());
            else if (ligne instanceof String numero) refs.add(numero);
            else if (ligne instanceof Object[] colonnes) refs.add((String)colonnes[0]);
            else refs.add((String)ligne.getClass().getMethod("numero").invoke(ligne));
        }
        return refs;
    }
}
