package ma.municity.controller;

import jakarta.annotation.security.DeclareRoles;
import jakarta.ejb.EJB;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import ma.municity.service.CompletudeService;
import ma.municity.service.CompletudeService.Refus;

import java.io.IOException;
import java.util.UUID;

@WebServlet("/completude")
@DeclareRoles({"RESPONSABLE_SERVICE", "INSTRUCTEUR", "ADMIN", "REGISSEUR"})
public class CompletudeServlet extends HttpServlet {
    private static final String CSRF = "portail.csrf";

    @EJB
    CompletudeService completude;

    @Override
    protected void service(HttpServletRequest req, HttpServletResponse res) throws IOException, ServletException {
        req.setCharacterEncoding("UTF-8");
        res.setHeader("Cache-Control", "no-store");
        if (req.getUserPrincipal() == null) {
            res.sendError(401);
            return;
        }
        if (req.isUserInRole("ADMIN") || req.isUserInRole("REGISSEUR")
                || !(req.isUserInRole("RESPONSABLE_SERVICE") || req.isUserInRole("INSTRUCTEUR"))) {
            res.sendError(403);
            return;
        }
        try {
            super.service(req, res);
        } catch (Refus refus) {
            res.sendError(refus.statut);
        }
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException, ServletException {
        var session = req.getSession();
        if (session.getAttribute(CSRF) == null) session.setAttribute(CSRF, UUID.randomUUID().toString());
        String langue = req.getParameter("lang");
        if ("fr".equals(langue) || "en".equals(langue)) session.setAttribute("lang", langue);
        req.setAttribute("lang", "en".equals(session.getAttribute("lang")) ? "en" : "fr");
        req.setAttribute("jeton", session.getAttribute(CSRF));
        var numeros = completude.numeros();
        req.setAttribute("numeros", numeros);
        String numero = req.getParameter("numero");
        if (numero == null && !numeros.isEmpty()) numero = numeros.getFirst();
        if (numero != null) req.setAttribute("dossier", completude.consulter(numero));
        req.getRequestDispatcher("/WEB-INF/completude.jsp").forward(req, res);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res) throws IOException, ServletException {
        var session = req.getSession(false);
        if (!req.isUserInRole("RESPONSABLE_SERVICE") || session == null
                || !(session.getAttribute(CSRF) instanceof String jeton) || !jeton.equals(req.getParameter("csrf"))) {
            res.sendError(403);
            return;
        }
        String numero = req.getParameter("numero");
        try {
            completude.deroger(numero, Long.parseLong(req.getParameter("version")), req.getParameter("motif"));
        } catch (NumberFormatException invalide) {
            res.sendError(400);
            return;
        } catch (Refus refus) {
            if (refus.statut != 400 && refus.statut != 409) throw refus;
            res.setStatus(refus.statut);
            req.setAttribute("erreur", refus.getMessage());
            doGet(req, res);
            return;
        }
        res.setStatus(303);
        res.setHeader("Location", req.getContextPath() + "/completude?numero=" + numero);
    }
}
