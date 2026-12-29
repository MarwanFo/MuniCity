package ma.municity.notification.email;

import ma.municity.notification.event.DomainEvent;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Construit les courriels en français simple (vouvoiement) au fuseau Africa/Casablanca.
 * N'inclut jamais de HTML brut ni de donnée personnelle superflue (ex. CIN).
 */
public final class EmailComposer {

    public static final ZoneId CASABLANCA = ZoneId.of("Africa/Casablanca");
    private static final DateTimeFormatter LOCAL_DATE_TIME =
            DateTimeFormatter.ofPattern("EEEE d MMMM yyyy 'à' HH:mm", Locale.FRENCH);

    private EmailComposer() {
    }

    public static EmailMessage compose(DomainEvent event) {
        return switch (event.type()) {
            case "AppointmentBooked" -> composeBooked(event);
            case "AppointmentCancelled" -> composeCancelled(event);
            case "DecisionIssued" -> composeDecision(event);
            default -> throw new IllegalArgumentException("Type non pris en charge: " + event.type());
        };
    }

    private static EmailMessage composeBooked(DomainEvent event) {
        ZonedDateTime local = event.startsAt().atZoneSameInstant(CASABLANCA);
        String formatted = LOCAL_DATE_TIME.format(local);
        String subject = "MuniCity — Confirmation de votre rendez-vous (" + event.annexId() + ")";
        String body = "Bonjour,\n\n"
                + "Votre rendez-vous au guichet est enregistré.\n"
                + "- Référence : " + event.appointmentId() + "\n"
                + "- Annexe : " + event.annexId() + "\n"
                + "- Date et heure locale (Maroc) : " + formatted + "\n\n"
                + "Référence de suivi : " + event.correlationId() + "\n\n"
                + "MuniCity — Portail citoyen\n";
        return new EmailMessage(event.recipientEmail(), subject, body, event.correlationId());
    }

    private static EmailMessage composeCancelled(DomainEvent event) {
        ZonedDateTime local = event.startsAt().atZoneSameInstant(CASABLANCA);
        String formatted = LOCAL_DATE_TIME.format(local);
        String reasonLabel = switch (event.reasonCode()) {
            case "UNCONFIRMED" -> "rendez-vous non confirmé dans le délai H-48";
            case "CITIZEN_REQUEST" -> "demande d'annulation du titulaire";
            case "ANNEX_CLOSURE" -> "fermeture exceptionnelle de l'annexe";
            default -> event.reasonCode();
        };
        String subject = "MuniCity — Annulation de votre rendez-vous (" + event.annexId() + ")";
        String body = "Bonjour,\n\n"
                + "Votre rendez-vous au guichet a été annulé.\n"
                + "- Référence : " + event.appointmentId() + "\n"
                + "- Annexe : " + event.annexId() + "\n"
                + "- Date et heure locale (Maroc) : " + formatted + "\n"
                + "- Motif : " + reasonLabel + "\n\n"
                + "Référence de suivi : " + event.correlationId() + "\n\n"
                + "MuniCity — Portail citoyen\n";
        return new EmailMessage(event.recipientEmail(), subject, body, event.correlationId());
    }

    private static EmailMessage composeDecision(DomainEvent event) {
        String outcomeLabel = switch (event.outcome()) {
            case "APPROVED" -> "Accord";
            case "REJECTED" -> "Refus motivé";
            case "MORE_INFORMATION_REQUIRED" -> "Complément demandé";
            default -> event.outcome();
        };
        String subject = "MuniCity — Décision disponible pour votre demande " + event.applicationId();
        String body = "Bonjour,\n\n"
                + "Une décision a été enregistrée pour votre demande.\n"
                + "- Demande : " + event.applicationId() + "\n"
                + "- Décision : " + event.decisionId() + "\n"
                + "- Résultat : " + outcomeLabel + "\n\n"
                + "Veuillez vous connecter au portail MuniCity pour consulter le détail complet.\n"
                + "Référence de suivi : " + event.correlationId() + "\n\n"
                + "MuniCity — Portail citoyen\n";
        return new EmailMessage(event.recipientEmail(), subject, body, event.correlationId());
    }
}

