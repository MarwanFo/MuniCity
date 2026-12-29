package ma.municity.controller;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import ma.municity.dto.FicheDemarche;
import ma.municity.service.CatalogueService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.mockito.Mockito.*;

class CatalogueServletTest {
    private final CatalogueServlet servlet = new CatalogueServlet();
    private final HttpServletRequest req = mock(HttpServletRequest.class);
    private final HttpServletResponse res = mock(HttpServletResponse.class);
    private final RequestDispatcher vue = mock(RequestDispatcher.class);
    private final FicheDemarche plan = new FicheDemarche("PLAN", "Plan", "URB", "Urbanisme",
            0, BigDecimal.ZERO, List.of(), List.of());

    @BeforeEach
    void preparer() {
        servlet.catalogue = mock(CatalogueService.class);
    }

    @Test
    void filtreConserveLesAutresServicesDansLeMenu() throws Exception {
        var acte = new FicheDemarche("ACTE", "Acte", "EC", "État civil",
                2, BigDecimal.TEN, List.of("Carte"), List.of());
        when(servlet.catalogue.lister()).thenReturn(List.of(acte, plan));
        when(req.getParameter("service")).thenReturn("URB");
        when(req.getRequestDispatcher("/WEB-INF/catalogue.jsp")).thenReturn(vue);
        servlet.doGet(req, res);
        verify(req).setAttribute("services", Map.of("URB", "Urbanisme", "EC", "État civil"));
        verify(req).setAttribute("fiches", List.of(plan));
        verify(vue).forward(req, res);
    }

    @Test
    void catalogueVideDisponible() throws Exception {
        when(req.getPathInfo()).thenReturn("/");
        when(req.getRequestDispatcher("/WEB-INF/catalogue.jsp")).thenReturn(vue);
        servlet.doGet(req, res);
        verify(req).setAttribute("fiches", List.of());
        verify(vue).forward(req, res);
    }

    @Test
    void detailParCode() throws Exception {
        when(req.getPathInfo()).thenReturn("/PLAN");
        when(servlet.catalogue.consulter("PLAN")).thenReturn(Optional.of(plan));
        when(req.getRequestDispatcher("/WEB-INF/demarche.jsp")).thenReturn(vue);
        servlet.doGet(req, res);
        verify(req).setAttribute("fiche", plan);
        verify(vue).forward(req, res);
    }

    @Test
    void serviceInconnuEtFichesInaccessibles() throws Exception {
        when(req.getParameter("service")).thenReturn("INCONNU");
        servlet.doGet(req, res);
        when(req.getPathInfo()).thenReturn("/ARCHIVE", "/PLAN/suite", "/<script>");
        servlet.doGet(req, res);
        servlet.doGet(req, res);
        servlet.doGet(req, res);
        verify(res, times(4)).sendError(404);
        verify(servlet.catalogue).consulter("ARCHIVE");
        verify(servlet.catalogue).lister();
        verifyNoMoreInteractions(servlet.catalogue);
    }
}
