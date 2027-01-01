package ma.municity.controller;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.*;
import ma.municity.service.DecisionService;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import static org.mockito.Mockito.*;

class DecisionServletTest {
    private final HttpServletRequest req=mock(HttpServletRequest.class);
    private final HttpServletResponse res=mock(HttpServletResponse.class);
    private final HttpSession session=mock(HttpSession.class);
    private final DecisionServlet servlet=new DecisionServlet();

    DecisionServletTest() {
        servlet.service=mock(DecisionService.class);
        when(req.getSession()).thenReturn(session);
        when(req.getSession(false)).thenReturn(session);
        when(req.getRequestDispatcher("/WEB-INF/decisions.jsp")).thenReturn(mock(RequestDispatcher.class));
        when(req.getParameter("csrf")).thenReturn("token");
        when(req.getRemoteAddr()).thenReturn("127.0.0.1");
    }

    @Test void protegerLesEcritures() throws Exception {
        servlet.doGet(req,res);
        verify(res).sendError(401);
        when(req.getUserPrincipal()).thenReturn(()->"sara");
        servlet.doGet(req,res);
        verify(res).sendError(403);
        when(req.isUserInRole("INSTRUCTEUR")).thenReturn(true);
        servlet.doPost(req,res);
        verify(res,times(2)).sendError(403);
        verifyNoInteractions(servlet.service);
    }

    @Test void consultationCitoyenneSansMandats() throws Exception {
        when(req.getUserPrincipal()).thenReturn(()->"test-a");
        when(req.isUserInRole("CITOYEN")).thenReturn(true);
        servlet.doGet(req,res);
        verify(servlet.service).dossiers();
        verify(servlet.service,never()).mandats();
        verify(session).setAttribute(eq("portail.csrf"),anyString());
        when(session.getAttribute("portail.csrf")).thenReturn("token");
        servlet.doPost(req,res);
        verify(res).sendError(403);
    }

    @Test void suspensionPuisSignature() throws Exception {
        when(req.getUserPrincipal()).thenReturn(()->"chef");
        when(req.isUserInRole("RESPONSABLE_SERVICE")).thenReturn(true);
        when(req.getAttribute("lang")).thenReturn("fr");
        when(req.getContextPath()).thenReturn("/municity");
        when(session.getAttribute("portail.csrf")).thenReturn("token");
        when(req.getParameter("action")).thenReturn("signer");
        when(req.getParameter("numero")).thenReturn("MC-1");
        when(req.getParameter("nature")).thenReturn("ACCORD");
        when(servlet.service.signer("MC-1","ACCORD",null,"127.0.0.1"))
                .thenReturn(new DecisionService.Resultat(503,"attente"),new DecisionService.Resultat(200,"signe"));
        servlet.doPost(req,res);
        verify(res).setStatus(503);
        verify(req).setAttribute("erreur","attente");
        servlet.doPost(req,res);
        verify(res).setStatus(303);
        verify(res).setHeader("Location","/municity/decisions?lang=fr");
    }

    @Test void accepterAvecIdentifiantValide() throws Exception {
        when(req.getUserPrincipal()).thenReturn(()->"sara");
        when(req.isUserInRole("INSTRUCTEUR")).thenReturn(true);
        when(session.getAttribute("portail.csrf")).thenReturn("token");
        when(req.getParameter("action")).thenReturn("accepter");
        servlet.doPost(req,res);
        verify(res).setStatus(400);
        var id=UUID.randomUUID();
        when(req.getParameter("id")).thenReturn(id.toString());
        when(servlet.service.accepter(id,"127.0.0.1")).thenReturn(new DecisionService.Resultat(200,"active"));
        servlet.doPost(req,res);
        verify(session).setAttribute("decision.succes","active");
    }
}
