package ma.municity.service;

import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import ma.municity.dto.PlaceOccupee;
import ma.municity.model.Citoyen;
import ma.municity.model.Creneau;
import ma.municity.model.RendezVous;
import ma.municity.model.RendezVous.Statut;
import ma.municity.service.ReservationRefusee.Motif;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Stateless
@TransactionAttribute(TransactionAttributeType.REQUIRED)
public class ReservationService {

    @PersistenceContext(unitName = "municity")
    EntityManager em;

    public UUID reserver(UUID citoyenId, UUID creneauId) {
        // Garder le même ordre de verrouillage pour toutes les réservations.
        Citoyen citoyen = em.find(Citoyen.class, citoyenId, LockModeType.PESSIMISTIC_WRITE);
        if (citoyen == null) {
            throw new ReservationRefusee(Motif.CITOYEN_INCONNU, "Citoyen introuvable.");
        }
        Creneau creneau = em.find(Creneau.class, creneauId, LockModeType.PESSIMISTIC_WRITE);
        if (creneau == null) {
            throw new ReservationRefusee(Motif.CRENEAU_INCONNU, "Créneau introuvable.");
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
        return reservation.getId();
    }
}
