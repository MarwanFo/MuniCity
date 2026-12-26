package ma.municity.notification;

import jakarta.ejb.MessageDrivenContext;
import jakarta.jms.Message;
import jakarta.persistence.EntityManager;
import ma.municity.notification.email.EmailComposer;
import ma.municity.notification.email.EmailDeliveryException;
import ma.municity.notification.email.EmailMessage;
import ma.municity.notification.email.EmailSender;
import ma.municity.notification.email.SmtpEmailSender;
import ma.municity.notification.event.EventParser;
import ma.municity.notification.messaging.NotificationQueueMdb;
import ma.municity.notification.model.DeliveryAttempt;
import ma.municity.notification.model.NotificationJob;
import ma.municity.notification.service.NotificationAttemptRecorder;
import ma.municity.notification.service.NotificationDispatchService;
import ma.municity.notification.service.NotificationDispatchService.DispatchResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.lang.reflect.Field;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class EmailDispatchTest {

    private Map<UUID, NotificationJob> jobs;
    private List<DeliveryAttempt> attempts;
    private NotificationAttemptRecorder recorder;
    private NotificationDispatchService dispatchService;
    private AtomicBoolean smtpUp;
    private List<EmailMessage> sentEmails;

    @BeforeEach
    void setUp() throws Exception {
        jobs = new HashMap<>();
        attempts = new ArrayList<>();
        smtpUp = new AtomicBoolean(true);
        sentEmails = new ArrayList<>();

        EntityManager em = mock(EntityManager.class);
        when(em.find(eq(NotificationJob.class), any(UUID.class)))
                .thenAnswer(inv -> jobs.get(inv.getArgument(1)));
        doAnswer(inv -> {
            if (inv.getArgument(0) instanceof DeliveryAttempt da) {
                attempts.add(da);
            }
            return null;
        }).when(em).persist(any());

        recorder = new NotificationAttemptRecorder();
        inject(recorder, "em", em);

        EmailSender fakeSender = message -> {
            if (!smtpUp.get()) {
                throw new EmailDeliveryException("SMTP_IO_ERROR", "Connection refused");
            }
            sentEmails.add(message);
        };

        dispatchService = new NotificationDispatchService();
        inject(dispatchService, "em", em);
        inject(dispatchService, "emailSender", fakeSender);
        inject(dispatchService, "attemptRecorder", recorder);
    }

    @Test
    void composesFrenchEmailWithAnnexAndCasablancaLocalTime() throws Exception {
        String bookedJson = readExample("appointment-booked.json");
        EmailMessage email = EmailComposer.compose(EventParser.parse(bookedJson));

        assertEquals("citoyen@example.test", email.to());
        assertEquals("demo-001", email.correlationId());
        assertTrue(email.subject().contains("ann-1"));
        assertTrue(email.body().contains("ann-1"));
        assertTrue(email.body().contains("rdv-17"));
        assertTrue(email.body().contains(bookingTimeInCasablanca()));
        assertTrue(email.body().contains("8 octobre 2026"));

        String cancelledJson = readExample("appointment-cancelled.json");
        EmailMessage cancelEmail = EmailComposer.compose(EventParser.parse(cancelledJson));
        assertTrue(cancelEmail.body().contains("annulé"));
        assertTrue(cancelEmail.body().contains("H-48"));

        String decisionJson = readExample("decision-issued.json");
        EmailMessage decisionEmail = EmailComposer.compose(EventParser.parse(decisionJson));
        assertTrue(decisionEmail.subject().contains("dem-54"));
        assertTrue(decisionEmail.body().contains("Accord"));
    }

    @Test
    void handlesSmtpOutageThenRecoversWithoutDuplicateEmail() throws Exception {
        UUID jobId = UUID.randomUUID();
        UUID eventId = UUID.fromString("00000000-0000-4000-8000-000000000001");
        NotificationJob job = new NotificationJob(
                jobId, eventId, "cit-42", "citoyen@example.test",
                "AppointmentBooked", "demo-001", readExample("appointment-booked.json"),
                OffsetDateTime.now(ZoneOffset.UTC)
        );
        jobs.put(jobId, job);

        // 1. SMTP down → RETRY recorded, exception thrown so MDB rolls back
        smtpUp.set(false);
        assertThrows(EmailDeliveryException.class, () -> dispatchService.dispatch(jobId));
        assertEquals(0, sentEmails.size());
        assertEquals("PENDING", job.getStatus());
        assertEquals(1, job.getAttempts());
        assertEquals(1, attempts.size());
        assertEquals("EMAIL", attempts.get(0).getChannel());
        assertEquals(1, attempts.get(0).getAttemptNumber());
        assertEquals("RETRY", attempts.get(0).getStatus());
        assertEquals("SMTP_IO_ERROR", attempts.get(0).getErrorCode());

        // 2. SMTP restored → SENT on attempt #2
        smtpUp.set(true);
        assertEquals(DispatchResult.SENT, dispatchService.dispatch(jobId));
        assertEquals(1, sentEmails.size());
        assertEquals("SENT", job.getStatus());
        assertEquals(2, job.getAttempts());
        assertNull(job.getLastError());
        assertEquals(2, attempts.size());
        assertEquals("SENT", attempts.get(1).getStatus());
        assertEquals(2, attempts.get(1).getAttemptNumber());

        // 3. Replay of same job → ALREADY_SENT, no second email
        assertEquals(DispatchResult.ALREADY_SENT, dispatchService.dispatch(jobId));
        assertEquals(1, sentEmails.size());
        assertEquals(2, attempts.size());
    }

    @Test
    void mdbCommitsOnSuccessAndRollsBackOnSmtpFailure() throws Exception {
        NotificationDispatchService mockDispatch = mock(NotificationDispatchService.class);
        MessageDrivenContext mdc = mock(MessageDrivenContext.class);
        NotificationQueueMdb mdb = new NotificationQueueMdb();
        inject(mdb, "dispatchService", mockDispatch);
        inject(mdb, "context", mdc);

        UUID jobId = UUID.randomUUID();
        Message msg = mock(Message.class);
        when(msg.getStringProperty("correlationId")).thenReturn("demo-001");
        when(msg.getStringProperty("jobId")).thenReturn(jobId.toString());

        when(mockDispatch.dispatch(jobId)).thenReturn(DispatchResult.SENT);
        mdb.onMessage(msg);
        verify(mdc, never()).setRollbackOnly();

        when(mockDispatch.dispatch(jobId)).thenThrow(new EmailDeliveryException("SMTP_IO_ERROR", "Down"));
        mdb.onMessage(msg);
        verify(mdc, times(1)).setRollbackOnly();
    }

    @Test
    void smtpEmailSenderSpeaksValidSmtpToLocalServer() throws Exception {
        AtomicReference<String> captured = new AtomicReference<>("");
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            int port = server.getLocalPort();
            Thread t = new Thread(() -> {
                try (Socket s = server.accept()) {
                    BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                    BufferedWriter out = new BufferedWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8));
                    out.write("220 localhost MailHog-test\r\n");
                    out.flush();
                    StringBuilder sb = new StringBuilder();
                    boolean inData = false;
                    String line;
                    while ((line = in.readLine()) != null) {
                        if (inData) {
                            if (".".equals(line)) {
                                inData = false;
                                out.write("250 OK queued\r\n");
                                out.flush();
                            } else {
                                sb.append(line).append('\n');
                            }
                        } else if (line.startsWith("EHLO") || line.startsWith("MAIL FROM") || line.startsWith("RCPT TO")) {
                            sb.append(line).append('\n');
                            out.write("250 OK\r\n");
                            out.flush();
                        } else if ("DATA".equals(line)) {
                            out.write("354 Start mail input\r\n");
                            out.flush();
                            inData = true;
                        } else if ("QUIT".equals(line)) {
                            out.write("221 Bye\r\n");
                            out.flush();
                            break;
                        }
                    }
                    captured.set(sb.toString());
                } catch (Exception ignored) {
                }
            });
            t.start();

            SmtpEmailSender sender = new SmtpEmailSender("127.0.0.1", port, "noreply@municity.local", 3000);
            EmailMessage email = EmailComposer.compose(EventParser.parse(readExample("appointment-booked.json")));
            sender.send(email);
            t.join(3000);
        }

        String wire = captured.get();
        assertTrue(wire.contains("MAIL FROM:<noreply@municity.local>"));
        assertTrue(wire.contains("RCPT TO:<citoyen@example.test>"));
        assertTrue(wire.contains("X-Correlation-ID: demo-001"));
        assertTrue(wire.contains("ann-1"));
        assertTrue(wire.contains(bookingTimeInCasablanca()));
    }

    private static String bookingTimeInCasablanca() {
        // L’exemple fixe un instant, le décalage local dépend des règles du fuseau.
        return OffsetDateTime.parse("2026-10-08T09:00:00+01:00")
                .atZoneSameInstant(ZoneId.of("Africa/Casablanca"))
                .format(DateTimeFormatter.ofPattern("HH:mm"));
    }

    private static String readExample(String fileName) throws Exception {
        return Files.readString(Path.of("..", "..", "docs", "contracts", "examples", fileName));
    }

    private static void inject(Object target, String name, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }
}

