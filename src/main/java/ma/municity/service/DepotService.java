package ma.municity.service;

import jakarta.annotation.Resource;
import jakarta.annotation.security.DeclareRoles;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.*;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import ma.municity.dto.Depot.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Stateless
@DeclareRoles({"CITOYEN", "ADMIN", "REGISSEUR"})
@RolesAllowed("CITOYEN")
public class DepotService {
    @PersistenceContext(unitName = "municity")
    EntityManager em;
    @Resource
    SessionContext contexte;
    @Inject
    StockagePieces stockage;

    private String sujet() {
        if (contexte.getCallerPrincipal() == null || contexte.isCallerInRole("ADMIN")
                || contexte.isCallerInRole("REGISSEUR")) throw DepotRefuse.interdit();
        return contexte.getCallerPrincipal().getName();
    }

    public Citoyen demandeur() {
        return demandeur(false);
    }

    private Citoyen demandeur(boolean confirmation) {
        // quota_demande prend FOR UPDATE : éviter la conversion de deux verrous partagés.
        List<?> lignes = em.createNativeQuery("""
                select id, prenom, nom, email from citoyen
                where sub_keycloak=?1 and archive_le is null
                """ + (confirmation ? "for update" : "for share"))
                .setParameter(1, sujet()).getResultList();
        if (lignes.isEmpty()) throw new DepotRefuse(403, "profil");
        Object[] r = (Object[]) lignes.getFirst();
        return new Citoyen((UUID) r[0], (String) r[1], (String) r[2], (String) r[3]);
    }

    public List<Demarche> demarches() {
        List<?> lignes = em.createNativeQuery("""
                select d.id, d.libelle, s.nom, d.revision, d.frais_mad, d.delai_jours, d.code
                from demarche d join service s on s.id=d.service_id
                where d.active and s.actif order by d.libelle, d.code
                """).getResultList();
        return lignes.stream().map(Object[].class::cast)
                .map(r -> new Demarche((UUID) r[0], (String) r[6], (String) r[1], (String) r[2],
                        (int) r[3], (BigDecimal) r[4], (int) r[5])).toList();
    }

    public List<Annexe> annexes() {
        List<?> lignes = em.createNativeQuery("select id, nom, ville from annexe where active order by nom")
                .getResultList();
        return lignes.stream().map(Object[].class::cast)
                .map(r -> new Annexe((UUID) r[0], (String) r[1], (String) r[2])).toList();
    }

    public List<Type> types(UUID demarche) {
        List<?> lignes = em.createNativeQuery("""
                select t.id, t.libelle, e.obligatoire from exigence_piece e
                join type_piece t on t.id=e.type_piece_id where e.demarche_id=?1
                order by e.obligatoire desc, t.libelle, t.id
                """).setParameter(1, demarche).getResultList();
        return lignes.stream().map(Object[].class::cast)
                .map(r -> new Type((UUID) r[0], (String) r[1], (boolean) r[2])).toList();
    }

    private Recu dejaDepose(UUID id, UUID citoyen) {
        List<?> lignes = em.createNativeQuery("""
                select numero, cast(echeance as varchar) from demande where id=?1 and citoyen_id=?2
                """).setParameter(1, id).setParameter(2, citoyen).getResultList();
        if (lignes.isEmpty()) return null;
        Object[] r = (Object[]) lignes.getFirst();
        return new Recu((String) r[0], LocalDate.parse((String) r[1]));
    }

    // Le reçu ne revient au Stateful qu'après le commit des données et des pièces.
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public Recu confirmer(Vue vue, List<JustificatifEnAttente> fichiers) {
        Citoyen citoyen = demandeur(true);
        if (!citoyen.id().equals(vue.citoyen().id())) throw DepotRefuse.interdit();
        Recu existant = dejaDepose(vue.depot(), citoyen.id());
        if (existant != null) return existant;
        if (!citoyen.equals(vue.citoyen()) || vue.etape() != 6 || vue.informations().isBlank()
                || vue.informations().length() > 2000) throw DepotRefuse.conflit();

        Demarche choix = vue.demarche();
        if (em.createNativeQuery("""
                select d.id from demarche d join service s on d.service_id=s.id
                join annexe a on a.id=?1
                where d.id=?2 and d.active and s.actif and a.active
                and d.revision=?3 and d.frais_mad=?4 and d.delai_jours=?5
                for share of d,s,a
                """).setParameter(1, vue.annexe().id()).setParameter(2, choix.id())
                .setParameter(3, choix.revision()).setParameter(4, choix.frais())
                .setParameter(5, choix.jours()).getResultList().isEmpty()) {
            throw new DepotRefuse(409, "catalogue");
        }
        List<Type> exigences = types(choix.id());
        if (!exigences.equals(vue.types())) throw new DepotRefuse(409, "catalogue");
        LocalDate jour = (LocalDate) em.createNativeQuery("""
                select cast(current_timestamp at time zone 'Africa/Casablanca' as date)
                """, LocalDate.class).getSingleResult();
        verifierPieces(exigences, fichiers, jour);

        String numero = "MC-" + vue.depot().toString().replace("-", "").toUpperCase(Locale.ROOT);
        int ajoute = em.createNativeQuery("""
                insert into demande(id, numero, citoyen_id, annexe_id, demarche_id, informations,
                                    statut, frais_mad, depose_le, echeance)
                select ?1, ?2, ?3, ?4, d.id, ?5, 'DEPOSEE', d.frais_mad, current_timestamp,
                       cast(current_timestamp at time zone 'Africa/Casablanca' as date) + d.delai_jours
                from demarche d where d.id=?6 on conflict (id) do nothing
                """).setParameter(1, vue.depot()).setParameter(2, numero).setParameter(3, citoyen.id())
                .setParameter(4, vue.annexe().id()).setParameter(5, vue.informations()).setParameter(6, choix.id())
                .executeUpdate();
        if (ajoute == 1) {
            for (JustificatifEnAttente fichier : fichiers) joindre(vue.depot(), fichier);
        }
        Recu recu = dejaDepose(vue.depot(), citoyen.id());
        if (recu == null) throw DepotRefuse.interdit();
        return recu;
    }

    static void verifierPieces(List<Type> types, Collection<JustificatifEnAttente> fichiers, LocalDate jour) {
        Set<Type> fournis = new HashSet<>();
        for (var fichier : fichiers) {
            var piece = fichier.piece();
            if (!types.contains(piece.type()) || !fournis.add(piece.type())) throw DepotRefuse.conflit();
            if (piece.expiration() != null && piece.expiration().isBefore(jour)) {
                throw new DepotRefuse(400, "expiree");
            }
        }
        if (types.stream().anyMatch(t -> t.obligatoire() && !fournis.contains(t))) {
            throw new DepotRefuse(400, "manquante");
        }
    }

    private void joindre(UUID depot, JustificatifEnAttente fichier) {
        var piece = fichier.piece();
        byte[] contenu = fichier.contenu();
        String mime = switch (piece.format()) {
            case "jpg" -> "image/jpeg";
            case "png" -> "image/png";
            case "pdf" -> "application/pdf";
            default -> throw DepotRefuse.conflit();
        };
        FormatPiece.verifier("piece." + piece.format(), mime, contenu);
        UUID cle = stockage.enregistrer(contenu);
        em.createNativeQuery("""
                insert into piece_justificative(demande_id,type_piece_id,cle_stockage,mime,taille_octets,expire_le)
                values (?1,?2,?3,?4,?5,cast(nullif(?6,'') as date))
                """).setParameter(1, depot).setParameter(2, piece.type().id()).setParameter(3, cle)
                .setParameter(4, mime).setParameter(5, contenu.length)
                .setParameter(6, Objects.toString(piece.expiration(), "")).executeUpdate();
    }
}
