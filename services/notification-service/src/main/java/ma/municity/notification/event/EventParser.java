package ma.municity.notification.event;

import jakarta.json.Json;
import jakarta.json.JsonException;
import jakarta.json.JsonNumber;
import jakarta.json.JsonObject;
import jakarta.json.JsonReader;
import jakarta.json.JsonString;
import jakarta.json.JsonValue;

import java.io.StringReader;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Parseur/validateur strict du contrat JMS v1 (docs/contracts/events-v1.schema.json).
 * Rejette tout champ inconnu (schéma fermé) afin d'éviter la fuite de données personnelles.
 */
public final class EventParser {

    private static final Pattern UUID_RE =
            Pattern.compile("^[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}$");
    private static final Pattern INSTANT_RE =
            Pattern.compile("^[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}(\\.[0-9]+)?(Z|[+-][0-9]{2}:[0-9]{2})$");
    private static final Pattern EMAIL_RE =
            Pattern.compile("^[^@\\s]+@[^@\\s]+$");

    private static final Set<String> REASON_CODES =
            Set.of("UNCONFIRMED", "CITIZEN_REQUEST", "ANNEX_CLOSURE");
    private static final Set<String> OUTCOMES =
            Set.of("APPROVED", "REJECTED", "MORE_INFORMATION_REQUIRED");

    private static final Set<String> BOOKED_KEYS = Set.of(
            "version", "type", "eventId", "occurredAt", "correlationId",
            "citizenId", "recipientEmail", "appointmentId", "annexId", "startsAt");
    private static final Set<String> CANCELLED_KEYS = Set.of(
            "version", "type", "eventId", "occurredAt", "correlationId",
            "citizenId", "recipientEmail", "appointmentId", "annexId", "startsAt", "reasonCode");
    private static final Set<String> DECISION_KEYS = Set.of(
            "version", "type", "eventId", "occurredAt", "correlationId",
            "citizenId", "recipientEmail", "applicationId", "decisionId", "outcome");

    private EventParser() {
    }

    public static DomainEvent parse(String json) {
        if (json == null || json.isBlank()) {
            throw new InvalidEventException("Message JSON vide");
        }
        final JsonObject obj;
        try (JsonReader reader = Json.createReader(new StringReader(json))) {
            JsonValue val = reader.read();
            if (val.getValueType() != JsonValue.ValueType.OBJECT) {
                throw new InvalidEventException("Le message doit être un objet JSON");
            }
            obj = val.asJsonObject();
        } catch (JsonException ex) {
            throw new InvalidEventException("JSON mal formé", ex);
        }

        int version = requireIntVersionOne(obj);
        String type = requireNonBlank(obj, "type");
        UUID eventId = requireUuid(obj, "eventId");
        OffsetDateTime occurredAt = requireInstant(obj, "occurredAt");
        String correlationId = requireNonBlank(obj, "correlationId");
        String citizenId = requireNonBlank(obj, "citizenId");
        String recipientEmail = requireEmail(obj, "recipientEmail");

        return switch (type) {
            case "AppointmentBooked" -> {
                requireExactKeys(obj, BOOKED_KEYS, type);
                yield new DomainEvent(
                        version, type, eventId, occurredAt, correlationId, citizenId, recipientEmail,
                        requireNonBlank(obj, "appointmentId"),
                        requireNonBlank(obj, "annexId"),
                        requireInstant(obj, "startsAt"),
                        null, null, null, null, json
                );
            }
            case "AppointmentCancelled" -> {
                requireExactKeys(obj, CANCELLED_KEYS, type);
                String reasonCode = requireNonBlank(obj, "reasonCode");
                if (!REASON_CODES.contains(reasonCode)) {
                    throw new InvalidEventException("reasonCode invalide: " + reasonCode);
                }
                yield new DomainEvent(
                        version, type, eventId, occurredAt, correlationId, citizenId, recipientEmail,
                        requireNonBlank(obj, "appointmentId"),
                        requireNonBlank(obj, "annexId"),
                        requireInstant(obj, "startsAt"),
                        reasonCode, null, null, null, json
                );
            }
            case "DecisionIssued" -> {
                requireExactKeys(obj, DECISION_KEYS, type);
                String outcome = requireNonBlank(obj, "outcome");
                if (!OUTCOMES.contains(outcome)) {
                    throw new InvalidEventException("outcome invalide: " + outcome);
                }
                yield new DomainEvent(
                        version, type, eventId, occurredAt, correlationId, citizenId, recipientEmail,
                        null, null, null, null,
                        requireNonBlank(obj, "applicationId"),
                        requireNonBlank(obj, "decisionId"),
                        outcome, json
                );
            }
            default -> throw new InvalidEventException("Type d'événement non supporté: " + type);
        };
    }

    private static int requireIntVersionOne(JsonObject obj) {
        JsonValue val = obj.get("version");
        if (val == null || val.getValueType() != JsonValue.ValueType.NUMBER) {
            throw new InvalidEventException("Champ version manquant ou non numérique");
        }
        JsonNumber num = (JsonNumber) val;
        if (!num.isIntegral() || num.intValueExact() != 1) {
            throw new InvalidEventException("Version d'événement non supportée (attendu: 1)");
        }
        return 1;
    }

    private static String requireNonBlank(JsonObject obj, String field) {
        JsonValue val = obj.get(field);
        if (val == null || val.getValueType() != JsonValue.ValueType.STRING) {
            throw new InvalidEventException("Champ obligatoire manquant ou non texte: " + field);
        }
        String text = ((JsonString) val).getString();
        if (text.isBlank()) {
            throw new InvalidEventException("Champ obligatoire vide: " + field);
        }
        return text;
    }

    private static UUID requireUuid(JsonObject obj, String field) {
        String raw = requireNonBlank(obj, field);
        if (!UUID_RE.matcher(raw).matches()) {
            throw new InvalidEventException("UUID invalide pour " + field);
        }
        return UUID.fromString(raw);
    }

    private static OffsetDateTime requireInstant(JsonObject obj, String field) {
        String raw = requireNonBlank(obj, field);
        if (!INSTANT_RE.matcher(raw).matches()) {
            throw new InvalidEventException("Instant RFC 3339 invalide pour " + field);
        }
        try {
            return OffsetDateTime.parse(raw);
        } catch (DateTimeParseException ex) {
            throw new InvalidEventException("Date-heure invalide pour " + field, ex);
        }
    }

    private static String requireEmail(JsonObject obj, String field) {
        String raw = requireNonBlank(obj, field);
        if (!EMAIL_RE.matcher(raw).matches()) {
            throw new InvalidEventException("Adresse courriel invalide pour " + field);
        }
        return raw;
    }

    private static void requireExactKeys(JsonObject obj, Set<String> allowed, String type) {
        if (!obj.keySet().equals(allowed)) {
            throw new InvalidEventException("Propriétés invalides pour " + type + ": " + obj.keySet());
        }
    }
}

