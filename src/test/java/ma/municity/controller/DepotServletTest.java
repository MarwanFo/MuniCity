package ma.municity.controller;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.*;
import ma.municity.service.DepotRefuse;
import ma.municity.service.ParcoursDepot;
import ma.municity.service.StockagePieces;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.util.UUID;

import static org.mockito.Mockito.*;

class DepotServletTest {
    private final HttpServletRequest req = mock(HttpServletRequest.class);
    private final HttpServletResponse res = mock(HttpServletResponse.class);
    private final HttpSession session = mock(HttpSession.class);
    private final RequestDispatcher jsp = mock(RequestDispatcher.class);
    private final DepotServlet servlet = new DepotServlet();
    private final UUID id = UUID.randomUUID();

    @BeforeEach
    void initialiser() {
        servlet.parcours = mock(ParcoursDepot.class);
        when(req.getUserPrincipal()).thenReturn(() -> "citoyen");
        when(req.isUserInRole("CITOYEN")).thenReturn(true);
        when(req.getSession(false)).thenReturn(session);
        when(req.getSession()).thenReturn(session);
        when(req.getContextPath()).thenReturn("/municity");
        when(req.getRequestDispatcher("/WEB-INF/depot.jsp")).thenReturn(jsp);
        when(req.getMethod()).thenReturn("POST");
        when(req.getParameter("action")).thenReturn("suivant");
        when(req.getParameter("version")).thenReturn("2");
        when(req.getParameter("depot")).thenReturn(id.toString());
        when(session.getAttribute("portail.csrf")).thenReturn("secret-test");
        when(req.getParameter("csrf")).thenReturn("secret-test");
    }

    @Test
    void authentificationRoleEtCsrf() throws Exception {
        when(req.getUserPrincipal()).thenReturn(null);
        servlet.service(req, res);
        verify(res).sendError(401);
        when(req.getUserPrincipal()).thenReturn(() -> "test");
        when(req.isUserInRole("REGISSEUR")).thenReturn(true);
        servlet.service(req, res);
        when(req.isUserInRole("REGISSEUR")).thenReturn(false);
        when(req.getParameter("csrf")).thenReturn("autre");
        servlet.service(req, res);
        verify(res, times(2)).sendError(403);
        verifyNoInteractions(servlet.parcours);
    }

    @Test
    void afficheSansCacheEtGenereJeton() throws Exception {
        when(req.getMethod()).thenReturn("GET");
        when(req.getParameter("lang")).thenReturn("en");
        when(session.getAttribute("portail.csrf")).thenReturn(null);
        servlet.service(req, res);
        verify(session).setAttribute("lang", "en");
        verify(session).setAttribute(eq("portail.csrf"), anyString());
        verify(res).setHeader("Cache-Control", "no-store");
        verify(jsp).forward(req, res);
    }

    @Test
    void actionPuisRedirection() throws Exception {
        when(req.getParameter("informations")).thenReturn("Acte");
        servlet.service(req, res);
        verify(servlet.parcours).naviguer(id, 2, "suivant", null, null, "Acte");
        verify(res).setStatus(303);
        verify(res).setHeader("Location", "/municity/depot");
    }

    @Test
    void erreurResteSurFormulaire() throws Exception {
        doThrow(new DepotRefuse(409, "conflit")).when(servlet.parcours)
                .naviguer(id, 2, "suivant", null, null, null);
        servlet.service(req, res);
        verify(res).setStatus(409);
        verify(req).setAttribute("erreur", "conflit");
        verify(jsp).forward(req, res);
    }

    @Test
    void fichierJoindreNettoyageEtLimite() throws Exception {
        var fichier = mock(Part.class);
        when(req.getParameter("action")).thenReturn("joindre");
        when(req.getContentType()).thenReturn("multipart/form-data; boundary=test");
        when(req.getPart("fichier")).thenReturn(fichier);
        when(fichier.getSize()).thenReturn(12L);
        when(fichier.getSubmittedFileName()).thenReturn("test.pdf");
        when(fichier.getContentType()).thenReturn("application/pdf");
        when(fichier.getInputStream()).thenReturn(new ByteArrayInputStream(new byte[12]));
        UUID type = UUID.randomUUID();
        when(req.getParameter("type")).thenReturn(type.toString());
        servlet.service(req, res);
        when(fichier.getSize()).thenReturn(StockagePieces.MAX + 1L);
        servlet.service(req, res);
        verify(servlet.parcours).joindre(eq(id), eq(2L), eq(type), isNull(), eq("test.pdf"), eq("application/pdf"), any());
        verify(res).setStatus(413);
        verify(fichier, times(2)).delete();
    }
}
