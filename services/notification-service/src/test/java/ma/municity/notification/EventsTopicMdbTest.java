package ma.municity.notification;

import jakarta.ejb.MessageDrivenContext;
import jakarta.jms.BytesMessage;
import jakarta.jms.TextMessage;
import ma.municity.notification.event.InvalidEventException;
import ma.municity.notification.messaging.EventsTopicMdb;
import ma.municity.notification.service.NotificationIngestionService;
import ma.municity.notification.service.NotificationIngestionService.IngestionResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.mockito.Mockito.*;

class EventsTopicMdbTest {

    private MessageDrivenContext mdc;
    private NotificationIngestionService ingestionService;
    private EventsTopicMdb mdb;

    @BeforeEach
    void setUp() throws Exception {
        mdc = mock(MessageDrivenContext.class);
        ingestionService = mock(NotificationIngestionService.class);
        mdb = new EventsTopicMdb();
        setField(mdb, "context", mdc);
        setField(mdb, "ingestionService", ingestionService);
    }

    @Test
    void commitsOnQueuedAndDuplicateEvents() throws Exception {
        TextMessage msg = mock(TextMessage.class);
        when(msg.getStringProperty("correlationId")).thenReturn("demo-001");
        when(msg.getText()).thenReturn("{}");
        when(ingestionService.ingest("{}")).thenReturn(IngestionResult.QUEUED, IngestionResult.DUPLICATE);

        mdb.onMessage(msg);
        mdb.onMessage(msg);

        verify(mdc, never()).setRollbackOnly();
    }

    @Test
    void rollsBackOnInvalidPayloadToTriggerBoundedDlqRetry() throws Exception {
        TextMessage msg = mock(TextMessage.class);
        when(msg.getStringProperty("correlationId")).thenReturn("bad-001");
        when(msg.getText()).thenReturn("{\"bad\":true}");
        when(ingestionService.ingest("{\"bad\":true}")).thenThrow(new InvalidEventException("Invalid"));

        mdb.onMessage(msg);

        verify(mdc, times(1)).setRollbackOnly();
    }

    @Test
    void rollsBackOnNonTextMessage() throws Exception {
        BytesMessage msg = mock(BytesMessage.class);
        when(msg.getStringProperty("correlationId")).thenReturn("bin-001");

        mdb.onMessage(msg);

        verify(mdc, times(1)).setRollbackOnly();
        verifyNoInteractions(ingestionService);
    }

    @Test
    void rollsBackOnTransientFailure() throws Exception {
        TextMessage msg = mock(TextMessage.class);
        when(msg.getStringProperty("correlationId")).thenReturn("tmp-001");
        when(msg.getText()).thenReturn("{}");
        when(ingestionService.ingest("{}")).thenThrow(new RuntimeException("DB unavailable"));

        mdb.onMessage(msg);

        verify(mdc, times(1)).setRollbackOnly();
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }
}

