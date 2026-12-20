package ma.municity.service;

import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import ma.municity.dto.PlaceOccupee;
import ma.municity.model.Annexe;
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

        RendezVous reservation = new RendezVous(citoyen, creneau, place, maintenant);
        em.persist(reservation);
        return reservation.getId();
    }
}
