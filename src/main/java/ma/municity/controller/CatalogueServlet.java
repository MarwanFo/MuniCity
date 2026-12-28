package ma.municity.controller;

import jakarta.ejb.EJB;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import ma.municity.dto.FicheDemarche;
import ma.municity.service.CatalogueService;

import java.io.IOException;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;

@WebServlet("/demarches/*")
public class CatalogueServlet extends HttpServlet {

    @EJB
    CatalogueService catalogue;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        res.setHeader("Cache-Control", "no-cache");
        req.setAttribute("demonstration", Boolean.parseBoolean(System.getenv("MUNICITY_CATALOGUE_DEMO")));
        String chemin = req.getPathInfo();
        if (chemin == null || chemin.equals("/")) {
            afficherListe(req, res);
            return;
        }
        if (!chemin.matches("/[A-Z0-9][A-Z0-9_-]{0,31}")) {
            res.sendError(404);
            return;
        }
        var fiche = catalogue.consulter(chemin.substring(1));
        if (fiche.isEmpty()) {
            res.sendError(404);
            return;
        }
        if ("1".equals(req.getParameter("deposer")) && req.getUserPrincipal() == null) {
            req.getSession().setAttribute("portail.demarcheConnexion", fiche.get().code());
            res.sendRedirect(req.getContextPath() + "/connexion");
            return;
        }
        req.setAttribute("fiche", fiche.get());
        req.getRequestDispatcher("/WEB-INF/demarche.jsp").forward(req, res);
    }

    private void afficherListe(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        var fiches = catalogue.lister();
        Map<String, String> services = new LinkedHashMap<>();
        fiches.stream().sorted(Comparator.comparing(FicheDemarche::service))
                .forEach(f -> services.put(f.codeService(), f.service()));
        String filtre = req.getParameter("service");
        if (filtre != null && !filtre.isBlank()) {
            if (!services.containsKey(filtre)) {
                res.sendError(404);
                return;
            }
            fiches = fiches.stream().filter(f -> f.codeService().equals(filtre)).toList();
            req.setAttribute("filtre", filtre);
        }
        req.setAttribute("services", services);
        req.setAttribute("fiches", fiches);
        req.getRequestDispatcher("/WEB-INF/catalogue.jsp").forward(req, res);
    }
}
