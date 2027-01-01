package ma.municity.controller;

import jakarta.ejb.EJB;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import ma.municity.dto.ProfilCitoyen;
import ma.municity.service.CompteCitoyenService;
import ma.municity.service.CompteRefuse;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;

@WebServlet("/mon-compte")
public class CompteCitoyenServlet extends HttpServlet {

    private static final String CSRF = "compte.csrf";
    private static final String SUJET = "compte.sujet";

    @EJB
    CompteCitoyenService comptes;

    @Override
    protected void service(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        res.setHeader("Cache-Control", "no-store");
        req.setCharacterEncoding("UTF-8");
        if (req.getUserPrincipal() == null) {
            res.sendError(401);
            return;
        }
        if (!req.isUserInRole("CITOYEN") || req.getParameter("id") != null
                || req.getParameter("citoyenId") != null || req.getParameter("sub") != null) {
            res.sendError(403);
            return;
        }
        super.service(req, res);
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        var compte = comptes.consulter();
        var session = req.getSession();
        String sub = req.getUserPrincipal().getName();
        if (!sub.equals(session.getAttribute(SUJET)) || session.getAttribute(CSRF) == null) {
            session.setAttribute(SUJET, sub);
            session.setAttribute(CSRF, UUID.randomUUID().toString());
        }
        req.setAttribute("archive", compte.archive());
        req.setAttribute("succes", session.getAttribute("compte.succes"));
        session.removeAttribute("compte.succes");
        afficher(req, res, compte.version(), compte.profil());
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        var session = req.getSession(false);
        if (session == null || !req.getUserPrincipal().getName().equals(session.getAttribute(SUJET))
                || !(session.getAttribute(CSRF) instanceof String jeton) || !jeton.equals(req.getParameter("csrf"))) {
            res.sendError(403);
            return;
        }
        long version;
        try {
            version = Long.parseLong(req.getParameter("version"));
        } catch (NumberFormatException e) {
            res.sendError(400);
            return;
        }
        ProfilCitoyen profil = null;
        try {
            if ("enregistrer".equals(req.getParameter("action"))) {
                profil = new ProfilCitoyen(req.getParameter("prenom"), req.getParameter("nom"),
                        req.getParameter("cin"), req.getParameter("rue"), req.getParameter("ville"),
                        req.getParameter("codePostal"), req.getParameter("adultes"), req.getParameter("mineurs"));
                comptes.enregistrer(profil, version);
                session.setAttribute("compte.succes", "Vos informations ont été enregistrées.");
            } else if ("archiver".equals(req.getParameter("action")) && "oui".equals(req.getParameter("confirmation"))) {
                comptes.archiver(version);
            } else {
                res.sendError(400);
                return;
            }
        } catch (CompteRefuse e) {
            res.setStatus(switch (e.motif()) {
                case ACCES -> 403;
                case CONFLIT -> 409;
                case SAISIE -> 400;
            });
            req.setAttribute("erreur", e.getMessage());
            req.setAttribute("erreurs", e.erreurs());
            afficher(req, res, version, profil == null ? comptes.consulter().profil() : profil);
            return;
        }
        res.setStatus(HttpServletResponse.SC_SEE_OTHER);
        res.setHeader("Location", req.getContextPath() + "/mon-compte");
    }

    private void afficher(HttpServletRequest req, HttpServletResponse res, long version, ProfilCitoyen profil)
            throws ServletException, IOException {
        req.setAttribute("version", version);
        req.setAttribute("champs", profil == null ? Map.of() : profil.champs());
        req.setAttribute("csrf", req.getSession().getAttribute(CSRF));
        req.getRequestDispatcher("/WEB-INF/compte.jsp").forward(req, res);
    }
}
