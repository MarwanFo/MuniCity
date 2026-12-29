package ma.municity.notification;

import jakarta.persistence.EntityManager;
import ma.municity.notification.event.DomainEvent;
import ma.municity.notification.event.EventParser;
import ma.municity.notification.event.InvalidEventException;
import ma.municity.notification.model.CancelledAppointment;
import ma.municity.notification.model.NotificationJob;
import ma.municity.notification.model.ReceivedEvent;
import ma.municity.notification.service.NotificationIngestionService;
import ma.municity.notification.service.NotificationIngestionService.IngestionResult;
import ma.municity.notification.service.NotificationJobQueue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class NotificationServiceTest {

    private Map<UUID, ReceivedEvent> receivedStore;
    private Map<String, CancelledAppointment> cancelledStore;
    private List<NotificationJob> jobStore;
    private List<UUID> enqueuedJobs;
    private NotificationIngestionService service;

    @BeforeEach
    void setUp() throws Exception {
        receivedStore = new HashMap<>();
        cancelledStore = new HashMap<>();
        jobStore = new ArrayList<>();
        enqueuedJobs = new ArrayList<>();

        EntityManager em = mock(EntityManager.class);
        when(em.find(eq(ReceivedEvent.class), any(UUID.class)))
                .thenAnswer(inv -> receivedStore.get(inv.getArgument(1)));
        when(em.find(eq(CancelledAppointment.class), any(String.class)))
                .thenAnswer(inv -> cancelledStore.get(inv.getArgument(1)));

        doAnswer(inv -> {
            Object entity = inv.getArgument(0);
            if (entity instanceof ReceivedEvent re) {
                if (receivedStore.containsKey(re.getEventId())) {
                    throw new IllegalStateException("Duplicate PK event_id");
                }
                receivedStore.put(re.getEventId(), re);
            } else if (entity instanceof CancelledAppointment ca) {
                cancelledStore.put(ca.getAppointmentId(), ca);
            } else if (entity instanceof NotificationJob nj) {
                jobStore.add(nj);
            }
            return null;
        }).when(em).persist(any());

        NotificationJobQueue queue = (jobId, event) -> enqueuedJobs.add(jobId);

        service = new NotificationIngestionService();
        injectField(service, "em", em);
        injectField(service, "jobQueue", queue);
    }

    @Test
    void parsesAllRealA02ContractExamples() throws Exception {
        DomainEvent booked = EventParser.parse(readExample("appointment-booked.json"));
        assertEquals("AppointmentBooked", booked.type());
        assertEquals("rdv-17", booked.appointmentId());
        assertEquals("cit-42", booked.citizenId());

        DomainEvent cancelled = EventParser.parse(readExample("appointment-cancelled.json"));
        assertEquals("AppointmentCancelled", cancelled.type());
        assertEquals("UNCONFIRMED", cancelled.reasonCode());

        DomainEvent decision = EventParser.parse(readExample("decision-issued.json"));
        assertEquals("DecisionIssued", decision.type());
        assertEquals("dem-54", decision.applicationId());
        assertEquals("APPROVED", decision.outcome());
    }

    @Test
    void consumesAppointmentBookedOnceDespiteReplay() throws Exception {
        String bookedJson = readExample("appointment-booked.json");

        assertEquals(IngestionResult.QUEUED, service.ingest(bookedJson));
        assertEquals(IngestionResult.DUPLICATE, service.ingest(bookedJson));

        assertEquals(1, receivedStore.size());
        assertEquals(1, jobStore.size());
        assertEquals(1, enqueuedJobs.size());
        assertEquals(jobStore.getFirst().getId(), enqueuedJobs.getFirst());
    }

    @Test
    void ignoresLateAppointmentBookedWhenCancellationArrivedFirst() throws Exception {
        String cancelledJson = readExample("appointment-cancelled.json");
        String bookedJson = readExample("appointment-booked.json");

        assertEquals(IngestionResult.QUEUED, service.ingest(cancelledJson));
        assertEquals(IngestionResult.IGNORED_LATE_BOOKING, service.ingest(bookedJson));

        assertEquals(2, receivedStore.size());
        assertEquals(1, jobStore.size());
        assertEquals("AppointmentCancelled", jobStore.getFirst().getEventType());
        assertEquals(1, enqueuedJobs.size());
        assertEquals("IGNORED_LATE_BOOKING",
                receivedStore.get(UUID.fromString("00000000-0000-4000-8000-000000000001")).getStatus());
    }

    @Test
    void rejectsInvalidAndPoisonPayloads() throws Exception {
        String cancelled = readExample("appointment-cancelled.json");
        String missingReason = cancelled.replace(",\n  \"reasonCode\": \"UNCONFIRMED\"", "")
                .replace(",\r\n  \"reasonCode\": \"UNCONFIRMED\"", "");
        assertThrows(InvalidEventException.class, () -> service.ingest(missingReason));

        String decision = readExample("decision-issued.json");
        String badOutcome = decision.replace("\"APPROVED\"", "\"PENDING\"");
        assertThrows(InvalidEventException.class, () -> service.ingest(badOutcome));

        String extraCin = decision.replace("\"outcome\": \"APPROVED\"",
                "\"outcome\": \"APPROVED\", \"cin\": \"AB123456\"");
        assertThrows(InvalidEventException.class, () -> service.ingest(extraCin));

        assertThrows(InvalidEventException.class, () -> service.ingest("{not-valid-json"));
        assertThrows(InvalidEventException.class, () -> service.ingest("   "));
        assertThrows(InvalidEventException.class, () -> service.ingest(
                decision.replace("\"version\": 1", "\"version\": 2")));
        assertThrows(InvalidEventException.class, () -> service.ingest(
                decision.replace("00000000-0000-4000-8000-000000000003", "not-a-uuid")));

        assertEquals(0, receivedStore.size());
        assertEquals(0, jobStore.size());
        assertEquals(0, enqueuedJobs.size());
    }

    private static String readExample(String fileName) throws Exception {
        return Files.readString(Path.of("..", "..", "docs", "contracts", "examples", fileName));
    }

    private static void injectField(Object target, String fieldName, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(fieldName);
        f.setAccessible(true);
        f.set(target, value);
    }
}

