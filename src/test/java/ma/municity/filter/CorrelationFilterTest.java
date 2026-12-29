package ma.municity.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import ma.municity.config.Correlation;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class CorrelationFilterTest {

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"guichet-06", " ", "ligne\r\nsuivante"})
    void propageUnIdentifiantValideOuGenereUnUuid(String entete) throws Exception {
        var requete = mock(HttpServletRequest.class);
        var reponse = mock(HttpServletResponse.class);
        var suite = mock(FilterChain.class);
        when(requete.getHeader("X-Correlation-ID")).thenReturn(entete);
        var filtre = new CorrelationFilter();
        filtre.correlation = new Correlation();
        filtre.doFilter(requete, reponse, suite);

        String id = filtre.correlation.id();
        if ("guichet-06".equals(entete)) {
            assertEquals(entete, id);
        } else {
            assertEquals(id, UUID.fromString(id).toString());
        }
        verify(reponse).setHeader("X-Correlation-ID", id);
        verify(suite).doFilter(requete, reponse);
    }
}
