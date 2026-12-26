package ma.municity.controller;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import ma.municity.service.SuiviDelais;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.*;

class DelaisServletTest {
    private final HttpServletRequest req = mock(HttpServletRequest.class);
    private final HttpServletResponse res = mock(HttpServletResponse.class);
    private final DelaisServlet servlet = new DelaisServlet();

    @Test
    void nonConnecteEtRoleNonAutorise() throws Exception {
        servlet.suivi = mock(SuiviDelais.class);
        servlet.doGet(req, res);
        verify(res).sendError(401);
        when(req.getUserPrincipal()).thenReturn(() -> "test");
        when(req.isUserInRole("CITOYEN")).thenReturn(true);
        servlet.doGet(req, res);
        verify(res).sendError(403);
        verifyNoInteractions(servlet.suivi);
    }

    @Test
    void filtreEtLangue() throws Exception {
        servlet.suivi = mock(SuiviDelais.class);
        when(req.getUserPrincipal()).thenReturn(() -> "test");
        when(req.isUserInRole("INSTRUCTEUR")).thenReturn(true);
        when(req.getParameter("demarche")).thenReturn("acte%", " acte ");
        when(req.getParameter("retard")).thenReturn("1");
        when(req.getParameter("lang")).thenReturn("en");
        var vue = mock(RequestDispatcher.class);
        when(req.getRequestDispatcher("/WEB-INF/delais.jsp")).thenReturn(vue);
        servlet.doGet(req, res);
        verify(res).sendError(400);
        verifyNoInteractions(servlet.suivi);
        servlet.doGet(req, res);
        verify(req).setAttribute("lang", "en");
        verify(servlet.suivi).consulter("ACTE", true);
        verify(vue).forward(req, res);
    }
}
