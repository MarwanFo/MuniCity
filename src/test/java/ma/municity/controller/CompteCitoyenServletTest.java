package ma.municity.controller;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import ma.municity.dto.CompteCitoyen;
import ma.municity.service.CompteCitoyenService;
import ma.municity.service.CompteRefuse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.*;

class CompteCitoyenServletTest {

    private final CompteCitoyenServlet servlet = new CompteCitoyenServlet();
    private final HttpServletRequest req = mock(HttpServletRequest.class);
    private final HttpServletResponse res = mock(HttpServletResponse.class);
    private final HttpSession session = mock(HttpSession.class);

    @BeforeEach
    void preparer() {
        servlet.comptes = mock(CompteCitoyenService.class);
        when(req.getMethod()).thenReturn("GET");
        when(req.getUserPrincipal()).thenReturn(() -> "test-a");
        when(req.isUserInRole("CITOYEN")).thenReturn(true);
        when(req.getSession()).thenReturn(session);
        when(req.getSession(false)).thenReturn(session);
        when(req.getContextPath()).thenReturn("/municity");
        when(req.getRequestDispatcher("/WEB-INF/compte.jsp")).thenReturn(mock(RequestDispatcher.class));
    }

    @Test
    void refuseLesVisiteursEtLesRequetesVisantUnTiers() throws Exception {
        when(req.getParameter("citoyenId")).thenReturn("test-b");
        servlet.service(req, res);
        when(req.getParameter("citoyenId")).thenReturn(null);
        when(req.isUserInRole("CITOYEN")).thenReturn(false);
        servlet.service(req, res);
        when(req.getUserPrincipal()).thenReturn(null);
        servlet.service(req, res);
        verify(res, times(2)).sendError(403);
        verify(res).sendError(401);
        verifyNoInteractions(servlet.comptes);
    }

    @Test
    void formulaireSansCacheEtAvecJeton() throws Exception {
        when(servlet.comptes.consulter()).thenReturn(new CompteCitoyen(null, -1, false));
        servlet.service(req, res);
        verify(res).setHeader("Cache-Control", "no-store");
        verify(session).setAttribute(eq("compte.csrf"), anyString());
        verify(req).setAttribute("version", -1L);
        verify(req.getRequestDispatcher("/WEB-INF/compte.jsp")).forward(req, res);
    }

    private void post(String action) {
        when(req.getMethod()).thenReturn("POST");
        when(req.getParameter("action")).thenReturn(action);
        when(req.getParameter("version")).thenReturn("3");
        when(req.getParameter("csrf")).thenReturn("jeton");
        when(session.getAttribute("compte.csrf")).thenReturn("jeton");
        when(session.getAttribute("compte.sujet")).thenReturn("test-a");
    }

    @Test
    void refuseUnJetonAbsentOuLieAUnAutreCompte() throws Exception {
        post("enregistrer");
        when(req.getParameter("csrf")).thenReturn(null);
        servlet.service(req, res);
        when(req.getParameter("csrf")).thenReturn("jeton");
        when(session.getAttribute("compte.sujet")).thenReturn("test-b");
        servlet.service(req, res);
        verify(res, times(2)).sendError(403);
        verifyNoInteractions(servlet.comptes);
    }

    @Test
    void archivageConfirmePuisRedirection() throws Exception {
        post("archiver");
        servlet.service(req, res);
        verify(res).sendError(400);
        verifyNoInteractions(servlet.comptes);
        when(req.getParameter("confirmation")).thenReturn("oui");
        servlet.service(req, res);
        verify(servlet.comptes).archiver(3);
        verify(res).setStatus(303);
        verify(res).setHeader("Location", "/municity/mon-compte");
    }

    @Test
    void gardeLesValeursApresConflitPuisRedirigeApresSucces() throws Exception {
        post("enregistrer");
        when(req.getParameter("nom")).thenReturn("Test");
        var erreur = mock(CompteRefuse.class);
        when(erreur.motif()).thenReturn(CompteRefuse.Motif.CONFLIT);
        doThrow(erreur).doNothing().when(servlet.comptes).enregistrer(any(), eq(3L));
        servlet.service(req, res);
        verify(res).setStatus(409);
        verify(req).setAttribute(eq("champs"), argThat(v -> v instanceof java.util.Map<?, ?> m && "Test".equals(m.get("nom"))));
        servlet.service(req, res);
        verify(res).setStatus(303);
    }
}
