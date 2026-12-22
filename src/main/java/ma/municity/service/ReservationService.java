package ma.municity.service;

import jakarta.annotation.security.DeclareRoles;
import jakarta.annotation.security.RolesAllowed;
import jakarta.interceptor.Interceptors;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import ma.municity.dto.CreneauGuichet;
import ma.municity.dto.PlaceOccupee;
import ma.municity.model.Annexe;
import ma.municity.model.Citoyen;
import ma.municity.model.Creneau;
import ma.municity.model.RendezVous;
import ma.municity.model.RendezVous.Statut;
import ma.municity.service.ReservationRefusee.Motif;
import ma.municity.config.Correlation;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Stateless
@DeclareRoles("CITOYEN")
@RolesAllowed("CITOYEN")
@Interceptors(ProprieteReservation.class)
@TransactionAttribute(TransactionAttributeType.REQUIRED)
public class ReservationService {

    @Inject
    Correlation correlation;

    @PersistenceContext(unitName = "municity")
    EntityManager em;

    public UUID citoyenId(String sub) {
        return em.createQuery("select c.id from Citoyen c where c.subKeycloak = :sub", UUID.class)
                .setParameter("sub", sub).getResultList().stream().findFirst().orElse(null);
    }

    public UUID creneauReserve(UUID reservation, UUID citoyen) {
        return em.createQuery("""
                select r.creneau.id from RendezVous r
                where r.id = :id and r.citoyen.id = :citoyen and r.statut in :actifs
                """, UUID.class)
                .setParameter("id", reservation).setParameter("citoyen", citoyen)
                .setParameter("actifs", List.of(Statut.RESERVE, Statut.CONFIRME))
                .getResultList().stream().findFirst().orElse(null);
    }

    public List<CreneauGuichet> creneauxAVenir(UUID citoyen) {
        return em.createQuery("""
                select new ma.municity.dto.CreneauGuichet(
                    c.id, a.nom, a.ville, c.debut, c.fin, c.capacite, count(r),
                    sum(case when r.citoyen.id = :citoyen then 1 else 0 end))
                from Creneau c join c.annexe a
                left join c.rendezVous r on r.statut in :actifs
                where c.debut > :maintenant
                group by c.id, a.nom, a.ville, c.debut, c.fin, c.capacite
                order by c.debut, a.nom, c.id
                """, CreneauGuichet.class)
                .setParameter("actifs", List.of(Statut.RESERVE, Statut.CONFIRME))
                .setParameter("citoyen", citoyen)
                .setParameter("maintenant", Instant.now()).getResultList();
    }

    public UUID reserver(UUID citoyenId, UUID creneauId) {
        // Garder le même ordre de verrouillage pour toutes les réservations.
        Citoyen citoyen = em.find(Citoyen.class, citoyenId, LockModeType.PESSIMISTIC_WRITE);
        if (citoyen == null || citoyen.estArchive()) {
            throw new ReservationRefusee(Motif.CITOYEN_INCONNU, "Citoyen introuvable.");
        }
        Creneau creneau = em.find(Creneau.class, creneauId, LockModeType.PESSIMISTIC_WRITE);
        if (creneau == null) {
            throw new ReservationRefusee(Motif.CRENEAU_INCONNU, "Créneau introuvable.");
        }

        Annexe annexe = em.find(Annexe.class, creneau.getAnnexe().getId(), LockModeType.PESSIMISTIC_READ);
        if (!annexe.isActive()) {
            throw new ReservationRefusee(Motif.CRENEAU_INCONNU, "Cette annexe est archivée.");
        }

        // Après l'attente du verrou, relire l'heure et les places réellement occupées.
        Instant maintenant = Instant.now();
        if (!creneau.getDebut().isAfter(maintenant)) {
            throw new ReservationRefusee(Motif.CRENEAU_COMMENCE, "Ce créneau a déjà commencé.");
        }
        List<PlaceOccupee> actifs = em.createNamedQuery("RendezVous.actifsParCreneau", PlaceOccupee.class)
                .setParameter("creneau", creneau)
                .setParameter("statuts", List.of(Statut.RESERVE, Statut.CONFIRME))
                .getResultList();

        // Une annulation peut avoir libéré une place au milieu de la liste triée.
        int place = 1;
        for (PlaceOccupee occupee : actifs) {
            if (citoyenId.equals(occupee.citoyenId())) {
                throw new ReservationRefusee(Motif.DEJA_RESERVE, "Vous avez déjà réservé ce créneau.");
            }
            if (occupee.numero() == place) {
                place++;
            }
        }
        if (place > creneau.getCapacite()) {
            throw new ReservationRefusee(Motif.CRENEAU_COMPLET,
                    "Ce créneau est complet. Veuillez choisir un autre créneau.");
        }

        long futurs = em.createQuery("""
                select count(r) from RendezVous r where r.citoyen = :citoyen
                and r.creneau.debut > :instant and r.statut in :actifs
                """, Long.class).setParameter("citoyen", citoyen).setParameter("instant", maintenant)
                .setParameter("actifs", List.of(Statut.RESERVE, Statut.CONFIRME)).getSingleResult();
        if (futurs >= 2) {
            throw new ReservationRefusee(Motif.QUOTA_ATTEINT, "Vous avez déjà deux rendez-vous à venir.");
        }
        if (Boolean.TRUE.equals(em.createNativeQuery("select suspension_en_ligne(?1, current_timestamp)")
                .setParameter(1, citoyenId).getSingleResult())) {
            throw new ReservationRefusee(Motif.SUSPENSION, "Réservation en ligne suspendue pour trois mois après quatre absences.");
        }
        RendezVous reservation = new RendezVous(citoyen, creneau, place, maintenant);
        em.persist(reservation);
        EvenementReservation.enregistrer(em, reservation.getId(), citoyen, creneau, maintenant, correlation.id());
        return reservation.getId();
    }
}
