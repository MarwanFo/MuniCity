package ma.municity.service;

import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import jakarta.annotation.security.DeclareRoles;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.*;
import jakarta.enterprise.context.SessionScoped;
import ma.municity.dto.Depot.*;

import java.io.InputStream;
import java.io.Serializable;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.TimeUnit;

@Stateful
@SessionScoped
@DeclareRoles({"CITOYEN", "ADMIN", "REGISSEUR"})
@RolesAllowed("CITOYEN")
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
@AccessTimeout(value = 15, unit = TimeUnit.SECONDS)
public class ParcoursDepot implements Serializable {
    private static final long serialVersionUID = 1L;
    private static final ZoneId ZONE = ZoneId.of("Africa/Casablanca");

    @EJB
    DepotService service;
    @jakarta.inject.Inject
    StockagePieces stockage;
    @Resource
    SessionContext contexte;

    private String sujet;
    private UUID depot = UUID.randomUUID();
    private long version;
    private int etape = 1;
    private Demarche demarche;
    private Annexe annexe;
    private Citoyen citoyen;
    private String informations = "";
    private List<Type> types = List.of();
    private final Map<UUID, JustificatifEnAttente> pieces = new LinkedHashMap<>();
    private Recu recu;

    private void identifier() {
        if (contexte.getCallerPrincipal() == null || contexte.isCallerInRole("ADMIN")
                || contexte.isCallerInRole("REGISSEUR")) throw DepotRefuse.interdit();
        String identite = contexte.getCallerPrincipal().getName();
        if (identite == null || identite.isBlank()) throw DepotRefuse.interdit();
        if (sujet == null) sujet = identite;
        if (!sujet.equals(identite)) throw DepotRefuse.interdit();
    }

    public Vue vue() {
        identifier();
        return new Vue(depot, etape, version, etape == 1 ? service.demarches() : List.of(),
                etape == 1 ? service.annexes() : List.of(), demarche, annexe, citoyen, informations, types,
                pieces.values().stream().map(JustificatifEnAttente::piece).toList(), recu);
    }

    public void naviguer(UUID id, long attendu, String action, UUID choix, UUID lieu, String saisie) {
        identifier();
        if (!depot.equals(id)) throw DepotRefuse.conflit();
        if (recu != null && "confirmer".equals(action)) return;
        if (attendu != version) throw DepotRefuse.conflit();
        switch (action) {
            case "recommencer" -> recommencer();
            case "retour" -> {
                if (etape < 2 || etape > 6) throw DepotRefuse.conflit();
                if (etape == 3 && saisie != null && saisie.length() <= 2000) informations = saisie;
                etape--;
            }
            case "suivant" -> {
                switch (etape) {
                    case 1 -> choisir(choix, lieu);
                    case 2 -> citoyen = service.demandeur();
                    case 3 -> {
                        if (saisie == null || saisie.isBlank() || saisie.length() > 2000
                                || saisie.indexOf(0) >= 0) throw new DepotRefuse(400, "saisie");
                        informations = saisie.strip();
                    }
                    case 4 -> DepotService.verifierPieces(types, pieces.values(), LocalDate.now(ZONE));
                    case 5 -> { /* Les frais sont calculés par le serveur. */ }
                    default -> throw DepotRefuse.conflit();
                }
                etape++;
            }
            case "retirer" -> {
                if (etape != 4 || !pieces.containsKey(choix)) throw DepotRefuse.conflit();
                pieces.remove(choix).effacer();
            }
            case "confirmer" -> {
                if (etape != 6) throw DepotRefuse.conflit();
                recu = service.confirmer(vue(), List.copyOf(pieces.values()));
                nettoyer();
                etape = 7;
            }
            default -> throw new DepotRefuse(400, "action");
        }
        version++;
    }

    private void choisir(UUID choix, UUID lieu) {
        Demarche selection = service.demarches().stream().filter(d -> d.id().equals(choix)).findFirst()
                .orElseThrow(() -> new DepotRefuse(400, "selection"));
        Annexe guichet = service.annexes().stream().filter(a -> a.id().equals(lieu)).findFirst()
                .orElseThrow(() -> new DepotRefuse(400, "selection"));
        Citoyen profil = service.demandeur();
        List<Type> exigences = service.types(choix);
        if (!selection.equals(demarche) || !types.equals(exigences)) nettoyer();
        types = exigences;
        citoyen = profil;
        annexe = guichet;
        demarche = selection;
    }

    public void joindre(UUID id, long attendu, UUID type, LocalDate expiration,
                        String nom, String mime, InputStream flux) {
        identifier();
        if (!depot.equals(id) || attendu != version || etape != 4) throw DepotRefuse.conflit();
        Type demande = types.stream().filter(t -> t.id().equals(type)).findFirst()
                .orElseThrow(() -> new DepotRefuse(400, "selection"));
        if (expiration != null && (expiration.isBefore(LocalDate.now(ZONE)) || expiration.getYear() > 9999)) {
            throw new DepotRefuse(400, "expiree");
        }
        var nouveau = JustificatifEnAttente.recevoir(stockage, demande, expiration, nom, mime, flux);
        var ancien = pieces.put(type, nouveau);
        if (ancien != null) ancien.effacer();
        version++;
    }

    private void recommencer() {
        nettoyer();
        depot = UUID.randomUUID();
        etape = 1;
        demarche = null;
        annexe = null;
        citoyen = null;
        informations = "";
        types = List.of();
        recu = null;
    }

    @PreDestroy
    private void nettoyer() {
        pieces.values().forEach(JustificatifEnAttente::effacer);
        pieces.clear();
    }
}
