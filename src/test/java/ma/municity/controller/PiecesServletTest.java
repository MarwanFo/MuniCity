package ma.municity.controller;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.http.*;
import ma.municity.dto.Justificatifs.Telechargement;
import ma.municity.service.PieceRefusee;
import ma.municity.service.PieceService;
import ma.municity.service.StockagePieces;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.util.UUID;

import static org.mockito.Mockito.*;

class PiecesServletTest {
    private final HttpServletRequest req = mock(HttpServletRequest.class);
    private final HttpServletResponse res = mock(HttpServletResponse.class);
    private final HttpSession session = mock(HttpSession.class);
    private final RequestDispatcher jsp = mock(RequestDispatcher.class);
    private final Part part = mock(Part.class);
    private final PiecesServlet servlet = new PiecesServlet();
    private final UUID type = UUID.randomUUID();

    @BeforeEach
    void initialiser() throws Exception {
        servlet.service = mock(PieceService.class);
        when(req.getUserPrincipal()).thenReturn(() -> "sujet");
        when(req.isUserInRole("CITOYEN")).thenReturn(true);
        when(req.getSession()).thenReturn(session);
        when(req.getSession(false)).thenReturn(session);
        when(req.getRequestDispatcher("/WEB-INF/pieces.jsp")).thenReturn(jsp);
        when(req.getContextPath()).thenReturn("/municity");
        when(req.getMethod()).thenReturn("POST");
        when(req.getContentType()).thenReturn("multipart/form-data; boundary=frontiere");
        when(req.getParameter("demande")).thenReturn("MC-1001");
        when(req.getParameter("type")).thenReturn(type.toString());
        when(req.getPart("fichier")).thenReturn(part);
        when(part.getSize()).thenReturn(4L);
        when(part.getContentType()).thenReturn("image/png");
        when(part.getSubmittedFileName()).thenReturn("nom.png");
        when(part.getInputStream()).thenReturn(new ByteArrayInputStream(new byte[4]));
        when(session.getAttribute("portail.csrf")).thenReturn("jeton");
        when(req.getParameter("csrf")).thenReturn("jeton");
    }

    @Test
    void redirectionEtNettoyageMultipart() throws Exception {
        servlet.service(req, res);
        verify(servlet.service).deposer(eq("MC-1001"), eq(type), isNull(), eq("nom.png"), eq("image/png"), any());
        verify(part).delete();
        verify(res).setStatus(303);
        verify(res).setHeader("Location", "/municity/pieces?demande=MC-1001");
    }

    @Test
    void refuseAnonymePuisAdminMemeCitoyen() throws Exception {
        when(req.getUserPrincipal()).thenReturn(null);
        servlet.service(req, res);
        verify(res).sendError(401);
        when(req.getUserPrincipal()).thenReturn(() -> "admin");
        when(req.isUserInRole("ADMIN")).thenReturn(true);
        servlet.service(req, res);
        verify(res).sendError(403);
        verifyNoInteractions(servlet.service);
    }

    @Test
    void refuseSansCsrfEtNettoie() throws Exception {
        when(req.getParameter("csrf")).thenReturn(null);
        servlet.service(req, res);
        verify(res).sendError(403);
        verify(part).delete();
        verifyNoInteractions(servlet.service);
    }

    @Test
    void refuseDepassementAvantLecture() throws Exception {
        when(part.getSize()).thenReturn(StockagePieces.MAX + 1L);
        servlet.service(req, res);
        verify(res).setStatus(413);
        verify(req).setAttribute("erreurPiece", 413);
        verify(part, never()).getInputStream();
        verify(part).delete();
    }

    @Test
    void limiteMultipartEtMauvaiseDate() throws Exception {
        when(req.getContentLengthLong()).thenReturn(StockagePieces.MAX + 65537L);
        servlet.service(req, res);
        verify(res).sendError(413);
        when(req.getContentLengthLong()).thenReturn(400L);
        when(req.getParameter("expiration")).thenReturn("2030-02-31");
        servlet.service(req, res);
        verify(res).setStatus(400);
        verify(part).delete();
    }

    @Test
    void listeEtGenereJetonSiAbsent() throws Exception {
        when(req.getMethod()).thenReturn("GET");
        when(req.getParameter("demande")).thenReturn(null);
        when(session.getAttribute("portail.csrf")).thenReturn(null);
        servlet.service(req, res);
        verify(session).setAttribute(eq("portail.csrf"), anyString());
        verify(servlet.service).demandes();
        verify(jsp).forward(req, res);
    }

    @Test
    void telechargementEnPieceJointe() throws Exception {
        UUID id = UUID.randomUUID();
        when(req.getMethod()).thenReturn("GET");
        when(req.getPathInfo()).thenReturn("/" + id);
        var flux = mock(ServletOutputStream.class);
        when(res.getOutputStream()).thenReturn(flux);
        byte[] octets = {1, 2, 3};
        when(servlet.service.telecharger(id)).thenReturn(new Telechargement("application/pdf", "pdf", octets));
        servlet.service(req, res);
        verify(res).setHeader("X-Content-Type-Options", "nosniff");
        verify(res).setHeader("Cache-Control", "private, no-store");
        verify(res).setHeader("Content-Disposition", "attachment; filename=\"piece-" + id + ".pdf\"");
        verify(flux).write(octets);
    }

    @Test
    void refuseIdentifiantInvalideEtLectureTierce() throws Exception {
        when(req.getMethod()).thenReturn("GET");
        when(req.getPathInfo()).thenReturn("/../../fichier.pdf");
        servlet.service(req, res);
        verifyNoInteractions(servlet.service);
        when(req.getPathInfo()).thenReturn("/" + UUID.randomUUID());
        when(servlet.service.telecharger(any())).thenThrow(PieceRefusee.interdite());
        servlet.service(req, res);
        verify(res, times(2)).sendError(403);
        verify(res, never()).getOutputStream();
    }
}
