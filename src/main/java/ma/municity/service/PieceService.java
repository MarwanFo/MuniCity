package ma.municity.service;

import jakarta.annotation.Resource;
import jakarta.annotation.security.DeclareRoles;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.EJB;
import jakarta.ejb.SessionContext;
import jakarta.ejb.Stateless;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import ma.municity.dto.ApercuDemande;
import ma.municity.dto.Justificatifs.*;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;

@Stateless
@DeclareRoles({"CITOYEN", "INSTRUCTEUR", "RESPONSABLE_SERVICE", "AGENT_GUICHET", "ADMIN", "REGISSEUR"})
@RolesAllowed({"CITOYEN", "INSTRUCTEUR", "RESPONSABLE_SERVICE", "AGENT_GUICHET"})
public class PieceService {
    private static final Logger LOG = Logger.getLogger(PieceService.class.getName());

    @Resource
    SessionContext contexte;
    @EJB
    AccesDemandes acces;
    @Inject
    StockagePieces stockage;
    @PersistenceContext(unitName = "municity")
    EntityManager em;

    public List<ApercuDemande> demandes() {
        verifierRole();
        return acces.liste();
    }

    public Dossier ouvrir(String numero) {
        ApercuDemande demande = autoriser(numero);
        List<?> types = em.createNativeQuery("""
                select t.id, t.libelle, e.obligatoire from demande d
                join exigence_piece e on e.demarche_id=d.demarche_id
                join type_piece t on t.id=e.type_piece_id
                where d.numero=?1 order by e.obligatoire desc, t.libelle
                """).setParameter(1, numero).getResultList();
        List<?> pieces = em.createNativeQuery("""
                select p.id, t.libelle, p.mime, p.taille_octets, cast(p.expire_le as varchar)
                from piece_justificative p join demande d on d.id=p.demande_id
                join type_piece t on t.id=p.type_piece_id
                where d.numero=?1 order by p.depose_le desc
                """).setParameter(1, numero).getResultList();
        return new Dossier(demande, types.stream().map(Object[].class::cast)
                .map(r -> new Type((UUID) r[0], (String) r[1], (boolean) r[2])).toList(),
                pieces.stream().map(Object[].class::cast).map(r -> new Piece((UUID) r[0], (String) r[1],
                        (String) r[2], (int) r[3], r[4] == null ? null : LocalDate.parse((String) r[4]))).toList(),
                proprietaire(numero));
    }

    @RolesAllowed("CITOYEN")
    public UUID deposer(String numero, UUID type, LocalDate expiration, String nom, String mime, InputStream flux) {
        autoriser(numero);
        if (!proprietaire(numero)) throw PieceRefusee.interdite();
        List<?> demandes = em.createNativeQuery("""
                select d.id from demande d join exigence_piece e on e.demarche_id=d.demarche_id
                where d.numero=?1 and e.type_piece_id=?2 for share of d,e
                """).setParameter(1, numero).setParameter(2, type).getResultList();
        if (demandes.isEmpty()) throw new PieceRefusee(400, "Type de pièce absent de cette démarche.");

        byte[] contenu;
        try {
            contenu = flux.readNBytes(StockagePieces.MAX + 1);
        } catch (IOException e) {
            throw new PieceRefusee(400, "Lecture du fichier impossible.");
        }
        if (contenu.length > StockagePieces.MAX) throw new PieceRefusee(413, "Le fichier dépasse 10 Mo.");
        FormatPiece format = FormatPiece.verifier(nom, mime, contenu);
        UUID id = UUID.randomUUID();
        UUID cle = stockage.enregistrer(contenu);
        em.createNativeQuery("""
                insert into piece_justificative(id, demande_id, type_piece_id, cle_stockage, mime,
                                               taille_octets, expire_le)
                values (?1, ?2, ?3, ?4, ?5, ?6, cast(nullif(?7,'') as date))
                """).setParameter(1, id).setParameter(2, demandes.getFirst()).setParameter(3, type)
                .setParameter(4, cle).setParameter(5, format.mime).setParameter(6, contenu.length)
                .setParameter(7, expiration == null ? "" : expiration.toString()).executeUpdate();
        tracer("depot", id);
        return id;
    }

    public Telechargement telecharger(UUID id) {
        verifierRole();
        List<?> resultats = em.createNativeQuery("""
                select d.numero, p.cle_stockage, p.mime, p.taille_octets
                from piece_justificative p join demande d on d.id=p.demande_id where p.id=?1
                """).setParameter(1, id).getResultList();
        if (resultats.isEmpty()) throw PieceRefusee.interdite();
        Object[] piece = (Object[]) resultats.getFirst();
        autoriser((String) piece[0]);
        FormatPiece format = FormatPiece.stocke((String) piece[2]);
        byte[] contenu = stockage.lire((UUID) piece[1], (int) piece[3]);
        tracer("lecture", id);
        return new Telechargement(format.mime, format.extension, contenu);
    }

    private ApercuDemande autoriser(String numero) {
        verifierRole();
        ApercuDemande demande = acces.consulter(numero);
        if (demande == null) throw PieceRefusee.interdite();
        return demande;
    }

    private void verifierRole() {
        if (contexte.isCallerInRole("ADMIN") || contexte.isCallerInRole("REGISSEUR")
                || contexte.getCallerPrincipal() == null) throw PieceRefusee.interdite();
    }

    private boolean proprietaire(String numero) {
        return contexte.isCallerInRole("CITOYEN") && !em.createNativeQuery("""
                select d.id from demande d join citoyen c on d.citoyen_id=c.id
                where d.numero=?1 and c.sub_keycloak=?2
                """).setParameter(1, numero).setParameter(2, contexte.getCallerPrincipal().getName())
                .getResultList().isEmpty();
    }

    private void tracer(String action, UUID id) {
        LOG.info(() -> "piece=" + id + " action=" + action + " sub="
                + contexte.getCallerPrincipal().getName().replaceAll("[^a-zA-Z0-9_-]", "_"));
    }
}
