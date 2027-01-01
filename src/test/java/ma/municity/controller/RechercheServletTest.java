package ma.municity.controller;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import ma.municity.dto.FiltresDossiers;
import ma.municity.service.RechercheDossiers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.mockito.Mockito.*;

class RechercheServletTest {
    private final RechercheServlet servlet = new RechercheServlet();
    private final HttpServletRequest req = mock(HttpServletRequest.class);
    private final HttpServletResponse res = mock(HttpServletResponse.class);

    @BeforeEach
    void preparer() {
        servlet.recherche = mock(RechercheDossiers.class);
        when(req.getUserPrincipal()).thenReturn(() -> "sujet");
    }

    @Test
    void sessionEtRoleObligatoires() throws Exception {
        servlet.doGet(req, res);
        verify(res).sendError(403);
        when(req.getUserPrincipal()).thenReturn(null);
        servlet.doGet(req, res);
        verify(res).sendError(401);
        verifyNoInteractions(servlet.recherche);
    }

    @Test
    void aucunComptageIndirectEnRegie() throws Exception {
        when(req.isUserInRole("REGISSEUR")).thenReturn(true);
        when(req.getParameter("nom")).thenReturn("Test");
        servlet.doGet(req, res);
        verify(res).sendError(403);
        verifyNoInteractions(servlet.recherche);
    }

    @Test
    void filtresInvalides() throws Exception {
        when(req.isUserInRole("CITOYEN")).thenReturn(true);
        for (String page : List.of("0", "-1", "x", "2147483647")) {
            when(req.getParameter("page")).thenReturn(page);
            servlet.doGet(req, res);
        }
        when(req.getParameter("page")).thenReturn("1");
        when(req.getParameter("date")).thenReturn("2026-02-29");
        servlet.doGet(req, res);
        when(req.getParameter("date")).thenReturn("");
        when(req.getParameter("numero")).thenReturn("x".repeat(65));
        servlet.doGet(req, res);
        verify(res, times(6)).sendError(400);
        verifyNoInteractions(servlet.recherche);
    }

    @Test
    void pageEtCriteresTransmis() throws Exception {
        when(req.isUserInRole("INSTRUCTEUR")).thenReturn(true);
        when(req.getParameter("numero")).thenReturn(" MC-2 ");
        when(req.getParameter("page")).thenReturn("2");
        when(req.getParameter("lang")).thenReturn("en");
        when(req.getParameter("date")).thenReturn("2026-06-02");
        var jsp = mock(RequestDispatcher.class);
        when(req.getRequestDispatcher("/WEB-INF/recherche.jsp")).thenReturn(jsp);
        servlet.doGet(req, res);
        verify(req).setAttribute("lang", "en");
        verify(res).setHeader("Cache-Control", "no-store");
        verify(servlet.recherche).rechercher(new FiltresDossiers("MC-2", "", "", "", "",
                LocalDate.of(2026, 6, 2), 2));
        verify(jsp).forward(req, res);
    }
}
