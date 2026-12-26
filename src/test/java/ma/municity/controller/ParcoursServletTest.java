package ma.municity.controller;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.http.*;
import ma.municity.service.ParcoursService;
import ma.municity.service.PaiementsService;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.mockito.Mockito.*;

class ParcoursServletTest {
    final HttpServletRequest req=mock(HttpServletRequest.class);
    final HttpServletResponse res=mock(HttpServletResponse.class);
    final HttpSession session=mock(HttpSession.class);
    final ParcoursServlet servlet=new ParcoursServlet();
    final UUID id=UUID.randomUUID();

    ParcoursServletTest() {
        servlet.paiements=mock(PaiementsService.class);
        servlet.service=mock(ParcoursService.class);
        when(req.getRequestDispatcher(anyString())).thenReturn(mock(RequestDispatcher.class));
        when(req.getRemoteAddr()).thenReturn("127.0.0.1");
        when(req.getSession()).thenReturn(session);
        when(req.getSession(false)).thenReturn(session);
        when(req.getContextPath()).thenReturn("/municity");
    }

    @Test void verificationPublique() throws Exception {
        when(req.getServletPath()).thenReturn("/verifier");
        when(req.getParameter("code")).thenReturn("faux",id.toString());
        servlet.doGet(req,res);
        verify(res).setStatus(404);
        verifyNoInteractions(servlet.service);
        var resultat=new ParcoursService.Verification("MC-2026-1","10/10/2026");
        when(servlet.service.verifier(eq(id),anyString())).thenReturn(resultat);
        servlet.doGet(req,res);
        verify(req).setAttribute("verification",resultat);
        verify(servlet.service).verifier(eq(id),anyString());
        verifyNoMoreInteractions(servlet.service);
    }

    @Test void historiqueLectureSeule() throws Exception {
        when(req.getServletPath()).thenReturn("/historique");
        servlet.doGet(req,res);
        verify(res).sendError(401);
        when(req.getUserPrincipal()).thenReturn(()->"test-a");
        when(req.isUserInRole("CITOYEN")).thenReturn(true);
        servlet.doGet(req,res);
        verify(servlet.service).historique("127.0.0.1");
        servlet.doPost(req,res);
        verify(res).sendError(405);
        when(req.getServletPath()).thenReturn("/delivrance");
        servlet.doPost(req,res);
        verify(res).sendError(403);
        verifyNoMoreInteractions(servlet.service);
    }

    @Test void delivranceEtTelechargement() throws Exception {
        when(req.getServletPath()).thenReturn("/delivrance");
        when(req.getUserPrincipal()).thenReturn(()->"guichet");
        when(req.isUserInRole("AGENT_GUICHET")).thenReturn(true);
        servlet.doGet(req,res);
        verify(servlet.service).guichet("127.0.0.1");
        servlet.doPost(req,res);
        verify(res).sendError(403);
        when(session.getAttribute("portail.csrf")).thenReturn("secret");
        when(req.getParameter("csrf")).thenReturn("secret");
        servlet.doPost(req,res);
        verify(res).sendError(400);
        when(req.getParameter("numero")).thenReturn("MC-1");
        when(servlet.service.delivrer("MC-1","127.0.0.1")).thenReturn(id);
        servlet.doPost(req,res);
        verify(res).setStatus(303);
        verify(res).setHeader("Location","/municity/document?id="+id);
        when(req.getServletPath()).thenReturn("/document");
        when(req.getParameter("id")).thenReturn(id.toString());
        servlet.doGet(req,res);
        verify(res,times(2)).sendError(403);
        byte[] pdf={1,2,3};
        when(servlet.service.telecharger(eq(id),anyString())).thenReturn(new ParcoursService.Fichier("MC-2026-1",pdf));
        var sortie=mock(ServletOutputStream.class);
        when(res.getOutputStream()).thenReturn(sortie);
        servlet.doGet(req,res);
        verify(sortie).write(pdf);
        verify(res).setContentType("application/pdf");
    }

    @Test void apiTechniqueProtegee() throws Exception {
        var api=new PaiementsServlet();
        api.service=mock(PaiementsService.class);
        when(req.getServletPath()).thenReturn("/api/v1/montants");
        api.doGet(req,res);
        verify(res).sendError(401);
        when(req.getUserPrincipal()).thenReturn(()->"test-a");
        api.doPut(req,res);
        verify(res).sendError(403);
        verifyNoInteractions(api.service);
        when(req.isUserInRole("PAYMENT_SERVICE")).thenReturn(true);
        when(req.getPathInfo()).thenReturn("/MC-1");
        api.doGet(req,res);
        verify(res).sendError(404);
        api.doPut(req,res);
        verify(res).sendError(405);
        when(req.getServletPath()).thenReturn("/api/v1/suivi-paiements");
        api.doPut(req,res);
        verify(res).sendError(415);
    }
}
