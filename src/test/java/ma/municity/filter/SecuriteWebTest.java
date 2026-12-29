package ma.municity.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.*;
import org.junit.jupiter.api.*;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.logging.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SecuriteWebTest {
    private final HttpServletRequest req = mock(HttpServletRequest.class);
    private final HttpServletResponse res = mock(HttpServletResponse.class);
    private final FilterChain suite = mock(FilterChain.class);
    private final HttpSession session = mock(HttpSession.class);
    private final SecuriteWeb securite = new SecuriteWeb();

    @BeforeEach
    void preparer() {
        when(req.getMethod()).thenReturn("GET");
        when(req.getSession()).thenReturn(session);
        when(req.getSession(false)).thenReturn(session);
        when(req.getServletPath()).thenReturn("/demandes");
        when(req.getUserPrincipal()).thenReturn(() -> "test-a");
    }

    @Test
    void authentificationPuisRoleEtEntetes() throws Exception {
        when(req.isSecure()).thenReturn(true);
        when(req.getUserPrincipal()).thenReturn(null);
        securite.doFilter(req, res, suite);
        verify(res).sendError(401);
        verify(res).setHeader(eq("Content-Security-Policy"), contains("frame-ancestors 'none'"));
        verify(res).setHeader("Strict-Transport-Security", "max-age=31536000");
        verify(res).setHeader("X-Frame-Options", "DENY");
        verify(res).setHeader("X-Content-Type-Options", "nosniff");
        when(req.getUserPrincipal()).thenReturn(() -> "admin");
        when(req.isUserInRole("ADMIN")).thenReturn(true);
        securite.doFilter(req, res, suite);
        verify(res).sendError(403);
        verifyNoInteractions(suite);
    }

    @Test
    void jetonObligatoireEtLieAuFormulaire() throws Exception {
        when(req.getMethod()).thenReturn("POST");
        when(req.getServletPath()).thenReturn("/deconnexion");
        when(session.getAttribute("portail.csrf")).thenReturn("session-a");
        securite.doFilter(req, res, suite);
        when(req.getParameter("csrf")).thenReturn("autre");
        securite.doFilter(req, res, suite);
        verify(res, times(2)).sendError(403);
        verifyNoInteractions(suite);
        when(req.getParameter("csrf")).thenReturn("session-a");
        securite.doFilter(req, res, suite);
        verify(suite).doFilter(req, res);
    }

    @Test
    void protegeLesTroisFormulairesDesAutresModules() throws Exception {
        when(req.getMethod()).thenReturn("POST");
        when(req.isUserInRole("CITOYEN")).thenReturn(true);
        when(req.isUserInRole("ADMIN")).thenReturn(true);
        for (String chemin : new String[]{"/rendez-vous", "/mon-compte", "/admin"}) {
            when(req.getServletPath()).thenReturn(chemin);
            securite.doFilter(req, res, suite);
        }
        verify(res, times(3)).sendError(403);
        verifyNoInteractions(suite);
    }

    @Test
    void lecteurAutoriseEtMenu() throws Exception {
        when(req.isUserInRole("INSTRUCTEUR")).thenReturn(true);
        securite.doFilter(req, res, suite);
        verify(session).setAttribute(eq("portail.csrf"), anyString());
        verify(req).setAttribute("voirDemandes", true);
        verify(req).setAttribute("administrateur", false);
        verify(suite).doFilter(req, res);
    }

    @Test
    void apiRefuseSansDivulguerDeDonnees() throws Exception {
        when(req.getServletPath()).thenReturn("/api/v1/demandes");
        var texte = new StringWriter();
        when(res.getWriter()).thenReturn(new PrintWriter(texte));
        securite.doFilter(req, res, suite);
        verify(res).setStatus(403);
        assertEquals("{\"error\":\"forbidden\"}", texte.toString());
        verifyNoInteractions(suite);
    }

    @Test
    void logRefusSansParametresEtAvecCorrelationSure() throws Exception {
        var logger = Logger.getLogger(JournalHttp.class.getName());
        Handler capture = mock(Handler.class);
        logger.addHandler(capture);
        try {
            when(req.getRequestURI()).thenReturn("/municity/demandes/MC-2;jsessionid=secret");
            when(req.getQueryString()).thenReturn("code=ne-pas-journaliser");
            when(req.getHeader("X-Correlation-ID")).thenReturn("incorrect\ntexte");
            when(res.getStatus()).thenReturn(403);
            new JournalHttp().doFilter(req, res, suite);
            verify(res).setHeader(eq("X-Correlation-ID"), matches("[a-f0-9-]{36}"));
            verify(capture).publish(argThat(r -> r.getMessage().contains("403")
                    && r.getMessage().contains("test-a") && r.getMessage().contains("MC-2")
                    && !r.getMessage().contains("code=") && !r.getMessage().contains("secret")));
        } finally {
            logger.removeHandler(capture);
        }
    }

    @Test
    void francaisParDefautEtChoixAnglais() throws Exception {
        new Encodage().doFilter(req, res, suite);
        verify(req).setAttribute("lang", "fr");
        verify(req).setCharacterEncoding("UTF-8");
        when(req.getParameter("lang")).thenReturn("en");
        when(session.getAttribute("lang")).thenReturn("en");
        new Encodage().doFilter(req, res, suite);
        verify(session).setAttribute("lang", "en");
        verify(req).setAttribute("lang", "en");
    }
}
