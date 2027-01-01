package ma.municity.controller;

import jakarta.annotation.security.DeclareRoles;
import jakarta.ejb.EJB;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import ma.municity.dto.FiltresDossiers;
import ma.municity.service.RechercheDossiers;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Set;

// Les mappings exacts laissent les fiches /demandes/{numero} et l'API à A08.
@WebServlet({"/demandes", "/demandes/"})
@DeclareRoles({"CITOYEN", "AGENT_GUICHET", "INSTRUCTEUR", "RESPONSABLE_SERVICE", "REGISSEUR"})
public class RechercheServlet extends HttpServlet {
    private static final Set<String> ROLES = Set.of("CITOYEN", "AGENT_GUICHET", "INSTRUCTEUR",
            "RESPONSABLE_SERVICE", "REGISSEUR");
    @EJB
    RechercheDossiers recherche;
    private boolean fichesDisponibles;

    @Override
    public void init() {
        fichesDisponibles = getServletContext().getServletRegistrations().values().stream()
                .anyMatch(r -> r.getMappings().contains("/demandes/*"));
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        res.setHeader("Cache-Control", "no-store");
        res.setHeader("Referrer-Policy", "no-referrer");
        if (req.getUserPrincipal() == null) {
            res.sendError(401);
            return;
        }
        if (ROLES.stream().noneMatch(req::isUserInRole)) {
            res.sendError(403);
            return;
        }
        FiltresDossiers filtres;
        try {
            String date = req.getParameter("date");
            String page = req.getParameter("page");
            filtres = new FiltresDossiers(req.getParameter("numero"), req.getParameter("nom"),
                    req.getParameter("demarche"), req.getParameter("statut"), req.getParameter("annexe"),
                    date == null || date.isEmpty() ? null : LocalDate.parse(date),
                    page == null ? 1 : Integer.parseInt(page));
        } catch (IllegalArgumentException | DateTimeParseException invalide) {
            res.sendError(400);
            return;
        }
        boolean regie = req.isUserInRole("REGISSEUR");
        if (regie && filtres.filtrePrive()) {
            res.sendError(403);
            return;
        }
        if (req.getAttribute("lang") == null) {
            req.setAttribute("lang", "en".equals(req.getParameter("lang")) ? "en" : "fr");
        }
        req.setAttribute("regie", regie);
        req.setAttribute("fiches", fichesDisponibles);
        req.setAttribute("filtres", filtres);
        req.setAttribute("resultat", recherche.rechercher(filtres));
        req.getRequestDispatcher("/WEB-INF/recherche.jsp").forward(req, res);
    }
}
