package ma.municity.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import java.util.logging.Handler;
import java.util.logging.Logger;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JournalMesuresTest {
    private final JournalHttp journal = new JournalHttp();
    private final HttpServletRequest req = mock(HttpServletRequest.class);
    private final HttpServletResponse res = mock(HttpServletResponse.class);
    private final FilterChain suite = mock(FilterChain.class);

    @Test
    void correlerLeRefusSansDivulguerLaSession() throws Exception {
        var logger = Logger.getLogger(JournalHttp.class.getName());
        var capture = mock(Handler.class);
        logger.addHandler(capture);
        try {
            when(req.getRequestURI()).thenReturn("/municity/test;jsessionid=secret");
            when(req.getHeader("X-Correlation-ID")).thenReturn("gw:18");
            when(res.getHeader("X-Correlation-ID")).thenReturn("gw:18");
            when(res.getStatus()).thenReturn(403);
            journal.doFilter(req, res, suite);
            verify(res).setHeader("X-Correlation-ID", "gw:18");
            verify(capture).publish(argThat(r -> r.getMessage().contains("gw:18")
                    && r.getMessage().contains("403") && !r.getMessage().contains("secret")));
            assertTrue(journal.mesures.prometheus().contains("4xx\"} 1"));
        } finally {
            logger.removeHandler(capture);
        }
    }

    @Test
    void compterUneExceptionEtIgnorerLeScrape() throws Exception {
        when(req.getRequestURI()).thenReturn("/test");
        when(req.getHeader("X-Correlation-ID")).thenReturn("danger\n");
        doThrow(new ServletException()).when(suite).doFilter(req, res);
        assertThrows(ServletException.class, () -> journal.doFilter(req, res, suite));
        verify(res).setHeader(eq("X-Correlation-ID"), matches("[a-f0-9-]{36}"));
        when(req.getServletPath()).thenReturn("/metrics");
        when(res.getStatus()).thenReturn(200);
        journal.doFilter(req, res, mock(FilterChain.class));
        var texte = journal.mesures.prometheus();
        assertTrue(texte.contains("5xx\"} 1"));
        assertTrue(texte.contains("municity_http_requests_total 1\n"));
        assertTrue(texte.contains("duration_seconds_count 1\n"));
    }
}
