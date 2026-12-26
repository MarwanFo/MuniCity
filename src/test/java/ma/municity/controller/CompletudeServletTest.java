package ma.municity.controller;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import ma.municity.service.CompletudeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.mockito.Mockito.*;

class CompletudeServletTest {
    private final HttpServletRequest req = mock(HttpServletRequest.class);
    private final HttpServletResponse res = mock(HttpServletResponse.class);
    private final HttpSession session = mock(HttpSession.class);
    private final CompletudeServlet servlet = new CompletudeServlet();

    @BeforeEach
    void preparer() {
        servlet.completude = mock(CompletudeService.class);
        when(req.getMethod()).thenReturn("POST");
        when(req.getSession(false)).thenReturn(session);
        when(session.getAttribute("portail.csrf")).thenReturn("jeton");
    }

    @Test
    void anonymePuisCompteMixte() throws Exception {
        servlet.service(req, res);
        verify(res).sendError(401);
        when(req.getUserPrincipal()).thenReturn(() -> "chef");
        when(req.isUserInRole("RESPONSABLE_SERVICE")).thenReturn(true);
        when(req.isUserInRole("ADMIN")).thenReturn(true);
        servlet.service(req, res);
        verify(res).sendError(403);
        verifyNoInteractions(servlet.completude);
    }

    @Test
    void instructeurEnLectureSeule() throws Exception {
        when(req.getUserPrincipal()).thenReturn(() -> "sara");
        when(req.isUserInRole("INSTRUCTEUR")).thenReturn(true);
        when(req.getParameter("csrf")).thenReturn("jeton");
        servlet.service(req, res);
        verify(res).sendError(403);
        verifyNoInteractions(servlet.completude);

        when(req.getMethod()).thenReturn("GET");
        when(req.getSession()).thenReturn(session);
        when(req.getParameter("lang")).thenReturn("en");
        var jsp = mock(RequestDispatcher.class);
        when(req.getRequestDispatcher("/WEB-INF/completude.jsp")).thenReturn(jsp);
        when(servlet.completude.numeros()).thenReturn(List.of("MC-1001"));
        servlet.service(req, res);
        verify(servlet.completude).consulter("MC-1001");
        verify(session).setAttribute("lang", "en");
        verify(jsp).forward(req, res);
    }

    @Test
    void jetonEtVersionObligatoiresPuisRedirection() throws Exception {
        when(req.getUserPrincipal()).thenReturn(() -> "chef");
        when(req.isUserInRole("RESPONSABLE_SERVICE")).thenReturn(true);
        when(req.getParameter("csrf")).thenReturn("autre");
        servlet.service(req, res);
        verify(res).sendError(403);
        when(req.getParameter("csrf")).thenReturn("jeton");
        servlet.service(req, res);
        verify(res).sendError(400);
        verifyNoInteractions(servlet.completude);

        when(req.getContextPath()).thenReturn("/municity");
        when(req.getParameter("version")).thenReturn("2");
        when(req.getParameter("numero")).thenReturn("MC-1001");
        when(req.getParameter("motif")).thenReturn("Régularisation prévue");
        servlet.service(req, res);
        verify(servlet.completude).deroger("MC-1001", 2, "Régularisation prévue");
        verify(res).setStatus(303);
        verify(res).setHeader("Location", "/municity/completude?numero=MC-1001");
    }
}
