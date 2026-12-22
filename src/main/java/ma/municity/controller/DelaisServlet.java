package ma.municity.controller;

import jakarta.annotation.security.DeclareRoles;
import jakarta.ejb.EJB;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import ma.municity.service.SuiviDelais;

import java.io.IOException;
import java.util.Locale;

@WebServlet("/delais")
@DeclareRoles({"INSTRUCTEUR", "RESPONSABLE_SERVICE", "AGENT_GUICHET", "REGISSEUR", "ADMIN"})
public class DelaisServlet extends HttpServlet {
    @EJB
    SuiviDelais suivi;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException, ServletException {
        res.setHeader("Cache-Control", "no-store");
        res.setHeader("Referrer-Policy", "no-referrer");
        if (req.getUserPrincipal() == null) {
            res.sendError(401);
            return;
        }
        if (req.isUserInRole("ADMIN") || req.isUserInRole("REGISSEUR")
                || !(req.isUserInRole("INSTRUCTEUR") || req.isUserInRole("RESPONSABLE_SERVICE")
                     || req.isUserInRole("AGENT_GUICHET"))) {
            res.sendError(403);
            return;
        }
        String saisie = req.getParameter("demarche");
        String code = saisie == null ? "" : saisie.strip().toUpperCase(Locale.ROOT);
        if (!code.isEmpty() && !code.matches("[A-Z0-9][A-Z0-9_-]{0,31}")) {
            res.sendError(400);
            return;
        }
        boolean retard = "1".equals(req.getParameter("retard"));
        if (req.getAttribute("lang") == null) {
            req.setAttribute("lang", "en".equals(req.getParameter("lang")) ? "en" : "fr");
        }
        req.setAttribute("code", code);
        req.setAttribute("retard", retard);
        req.setAttribute("suivi", suivi.consulter(code, retard));
        req.getRequestDispatcher("/WEB-INF/delais.jsp").forward(req, res);
    }
}
