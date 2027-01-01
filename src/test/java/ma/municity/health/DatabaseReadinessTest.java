package ma.municity.health;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;
import jakarta.persistence.Query;
import org.eclipse.microprofile.health.HealthCheckResponse.Status;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DatabaseReadinessTest {

    @Mock
    private EntityManager entityManager;

    @InjectMocks
    private DatabaseReadiness readiness;

    @Test
    void emptyDatabaseIsReadyAfterMigration() {
        Query query = mock(Query.class);
        when(query.getResultList()).thenReturn(List.of());
        when(entityManager.createNativeQuery(anyString())).thenReturn(query);

        var response = readiness.call();

        assertEquals("municity-db", response.getName());
        assertEquals(Status.UP, response.getStatus());
    }

    @Test
    void databaseFailureIsReportedWithoutConnectionDetails() {
        Query query = mock(Query.class);
        when(query.getResultList()).thenThrow(new PersistenceException("internal error"));
        when(entityManager.createNativeQuery(anyString())).thenReturn(query);

        var response = readiness.call();

        assertEquals(Status.DOWN, response.getStatus());
        assertTrue(response.getData().isEmpty());
    }
}
