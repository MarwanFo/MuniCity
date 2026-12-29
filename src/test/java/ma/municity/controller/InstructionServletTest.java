package ma.municity.controller;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.*;
import ma.municity.service.InstructionService;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import static org.mockito.Mockito.*;

class InstructionServletTest {
    private final HttpServletRequest req = mock(HttpServletRequest.class);
    private final HttpServletResponse res = mock(HttpServletResponse.class);
    private final HttpSession session = mock(HttpSession.class);
    private final InstructionServlet servlet = new InstructionServlet();

    InstructionServletTest() {
        servlet.service = mock(InstructionService.class);
        when(req.getSession()).thenReturn(session);
        when(req.getSession(false)).thenReturn(session);
        when(req.getRequestDispatcher("/WEB-INF/instruction.jsp")).thenReturn(mock(RequestDispatcher.class));
        when(req.getParameter("numero")).thenReturn("MC-1");
        when(req.getParameter("action")).thenReturn("prendre");
        when(req.getContextPath()).thenReturn("/municity");
        when(req.getParameter("csrf")).thenReturn("token");
    }

    @Test void sessionRoleEtCsrfObligatoires() throws Exception {
        servlet.doGet(req,res);
        verify(res).sendError(401);
        when(req.getUserPrincipal()).thenReturn(() -> "sara");
        servlet.doGet(req,res);
        verify(res).sendError(403);
        when(req.isUserInRole("INSTRUCTEUR")).thenReturn(true);
        servlet.doPost(req,res);
        verify(res,times(2)).sendError(403);
        verifyNoInteractions(servlet.service);
    }

    @Test void conflitEtRedirection() throws Exception {
        when(req.getUserPrincipal()).thenReturn(() -> "sara");
        when(req.isUserInRole("INSTRUCTEUR")).thenReturn(true);
        servlet.doGet(req,res);
        verify(session).setAttribute(eq("portail.csrf"),anyString());
        when(session.getAttribute("portail.csrf")).thenReturn("token");
        when(req.getParameter("lang")).thenReturn("en");
        servlet.doPost(req,res);
        verify(servlet.service).prendre("MC-1");
        verify(res).setStatus(303);
        verify(res).setHeader("Location","/municity/instruction?lang=en");
        doThrow(new InstructionService.Refus(409,"pris")).when(servlet.service).prendre("MC-1");
        servlet.doPost(req,res);
        verify(res).setStatus(409);
        verify(req).setAttribute("erreur","pris");
    }

    @Test void guichetLimiteAuxAbsences() throws Exception {
        when(req.getUserPrincipal()).thenReturn(() -> "guichet");
        when(req.isUserInRole("AGENT_GUICHET")).thenReturn(true);
        when(session.getAttribute("portail.csrf")).thenReturn("token");
        servlet.doPost(req,res);
        verify(res).setStatus(403);
        verifyNoInteractions(servlet.service);
        when(req.getParameter("action")).thenReturn("absence");
        servlet.doPost(req,res);
        verify(res).setStatus(400);
        UUID id = UUID.randomUUID();
        when(req.getParameter("numero")).thenReturn(id.toString());
        servlet.doPost(req,res);
        verify(servlet.service).absence(id);
    }
}
