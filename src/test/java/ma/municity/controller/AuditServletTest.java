package ma.municity.controller;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import ma.municity.audit.LectureAudit;
import org.junit.jupiter.api.Test;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.List;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuditServletTest {
    final AuditServlet servlet=new AuditServlet();
    final HttpServletRequest req=mock(HttpServletRequest.class);
    final HttpServletResponse res=mock(HttpServletResponse.class);

    AuditServletTest() {
        servlet.lecture=mock(LectureAudit.class);
        when(req.getUserPrincipal()).thenReturn(()->"admin");
        when(req.isUserInRole("ADMIN")).thenReturn(true);
    }

    private LectureAudit.Ligne ligne(long id) {
        return new LectureAudit.Ligne(id,"2026-10-01","=Test","Lecture","piece","A;\"B",
                "127.0.0.1","OK","correlation");
    }

    @Test void exportParLotsEtCellulesProtegees() throws Exception {
        when(req.getServletPath()).thenReturn("/audit.csv");
        when(req.getParameter("entite")).thenReturn("piece");
        var sortie=new StringWriter();
        when(res.getWriter()).thenReturn(new PrintWriter(sortie));
        var filtre=new LectureAudit.Filtre("","piece","",null,null);
        when(servlet.lecture.page(filtre,0,500)).thenReturn(LongStream.range(0,500)
                .mapToObj(n->ligne(501-n)).toList());
        when(servlet.lecture.page(filtre,2,500)).thenReturn(List.of(ligne(1)));
        servlet.doGet(req,res);
        verify(servlet.lecture).noter(true);
        assertEquals(502,sortie.toString().lines().count());
        assertTrue(sortie.toString().contains("\"'=Test\""));
        assertTrue(sortie.toString().contains("\"A;\"\"B\""));
        assertEquals("\"'@commande\"",AuditServlet.csv("\t@commande"));
    }

    @Test void adminSeulement() throws Exception {
        when(req.isUserInRole("ADMIN")).thenReturn(false);
        servlet.doGet(req,res);
        verify(res).sendError(403);
        when(req.getUserPrincipal()).thenReturn(null);
        servlet.doGet(req,res);
        verify(res).sendError(401);
        verifyNoInteractions(servlet.lecture);
    }

    @Test void datesEtPagination() throws Exception {
        when(req.getParameter("debut")).thenReturn("2026-04-02");
        when(req.getParameter("fin")).thenReturn("2026-04-01","2026-04-03");
        servlet.doGet(req,res);
        verify(res).sendError(400);
        var page=mock(RequestDispatcher.class);
        when(req.getRequestDispatcher("/WEB-INF/audit.jsp")).thenReturn(page);
        when(servlet.lecture.page(any(),eq(0L),eq(51))).thenReturn(LongStream.range(0,51)
                .mapToObj(n->ligne(100-n)).toList());
        servlet.doGet(req,res);
        verify(req).setAttribute("suite",51L);
        verify(page).forward(req,res);
    }
}
