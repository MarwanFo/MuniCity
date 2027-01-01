package ma.municity.controller;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.*;
import ma.municity.dto.ApercuDemande;
import ma.municity.service.AccesDemandes;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.Mockito.*;

class DemandesServletTest {
    @Test
    void urlInterditeOuInconnue() throws Exception {
        var req = mock(HttpServletRequest.class);
        var res = mock(HttpServletResponse.class);
        var servlet = new DemandesServlet();
        servlet.acces = mock(AccesDemandes.class);
        when(req.getPathInfo()).thenReturn("/MC-1002");
        when(req.getServletPath()).thenReturn("/demandes");
        servlet.doGet(req, res);
        verify(servlet.acces).consulter("MC-1002");
        verify(res).sendError(403);
        verify(req, never()).getRequestDispatcher(anyString());
    }

    @Test
    void renduListeEtAccueil() throws Exception {
        var req = mock(HttpServletRequest.class);
        var res = mock(HttpServletResponse.class);
        var servlet = new DemandesServlet();
        servlet.acces = mock(AccesDemandes.class);
        var liste = List.of(new ApercuDemande("MC-1", "Acte", "EN_COURS", BigDecimal.ONE));
        when(servlet.acces.liste()).thenReturn(liste);
        when(req.getServletPath()).thenReturn("/demandes");
        var jsp = mock(RequestDispatcher.class);
        when(req.getRequestDispatcher("/WEB-INF/demandes.jsp")).thenReturn(jsp);
        when(req.getRequestDispatcher("/WEB-INF/accueil-react.jsp")).thenReturn(jsp);
        servlet.doGet(req, res);
        verify(req).setAttribute("demandes", liste);
        new AccueilServlet().doGet(req, res);
        verify(jsp, times(2)).forward(req, res);
    }
}
