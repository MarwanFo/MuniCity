package ma.municity.controller;

import jakarta.annotation.security.DeclareRoles;
import jakarta.inject.Inject;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.MultipartConfig;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.*;
import ma.municity.service.DepotRefuse;
import ma.municity.service.ParcoursDepot;
import ma.municity.service.PieceRefusee;
import ma.municity.service.StockagePieces;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.UUID;

@WebServlet("/depot")
@DeclareRoles({"CITOYEN", "ADMIN", "REGISSEUR"})
@MultipartConfig(fileSizeThreshold = 0, maxFileSize = StockagePieces.MAX + 65536,
        maxRequestSize = StockagePieces.MAX + 65536)
public class DepotServlet extends HttpServlet {
    private static final String CSRF = "portail.csrf";

    @Inject
    ParcoursDepot parcours;

    @Override
    protected void service(HttpServletRequest req, HttpServletResponse res) throws IOException, ServletException {
        req.setCharacterEncoding("UTF-8");
        res.setHeader("Cache-Control", "no-store");
        res.setHeader("X-Content-Type-Options", "nosniff");
        res.setHeader("Content-Security-Policy", "default-src 'self'; frame-ancestors 'none'; base-uri 'none'; object-src 'none'; form-action 'self'");
        if (req.getUserPrincipal() == null) {
            res.sendError(401);
            return;
        }
        if (!req.isUserInRole("CITOYEN") || req.isUserInRole("ADMIN") || req.isUserInRole("REGISSEUR")) {
            res.sendError(403);
            return;
        }
        if ("POST".equals(req.getMethod())) {
            try {
                HttpSession session = req.getSession(false);
                if (session == null || !(session.getAttribute(CSRF) instanceof String jeton)
                        || !jeton.equals(req.getParameter("csrf"))) {
                    res.sendError(403);
                    return;
                }
                traiter(req);
                res.setStatus(303);
                res.setHeader("Location", req.getContextPath() + "/depot");
                return;
            } catch (DepotRefuse refus) {
                if (refus.statut() == 403 && !"profil".equals(refus.getMessage())) {
                    res.sendError(403);
                    return;
                }
                res.setStatus(refus.statut());
                req.setAttribute("erreur", refus.getMessage());
            } catch (PieceRefusee refus) {
                res.setStatus(refus.statut());
                req.setAttribute("erreur", refus.statut() == 415 ? "format" : "stockage");
            } catch (IllegalArgumentException | DateTimeParseException erreur) {
                res.sendError(400);
                return;
            }
        } else if (!"GET".equals(req.getMethod())) {
            res.sendError(405);
            return;
        }

        HttpSession session = req.getSession();
        String langue = req.getParameter("lang");
        if ("GET".equals(req.getMethod()) && ("fr".equals(langue) || "en".equals(langue))) {
            session.setAttribute("lang", langue);
        }
        req.setAttribute("lang", "en".equals(session.getAttribute("lang")) ? "en" : "fr");
        if (session.getAttribute(CSRF) == null) session.setAttribute(CSRF, UUID.randomUUID().toString());
        req.setAttribute("csrfDepot", session.getAttribute(CSRF));
        try {
            req.setAttribute("vue", parcours.vue());
        } catch (DepotRefuse refus) {
            res.sendError(refus.statut());
            return;
        }
        req.getRequestDispatcher("/WEB-INF/depot.jsp").forward(req, res);
    }

    private void traiter(HttpServletRequest req) throws IOException, ServletException {
        UUID id = uuid(req.getParameter("depot"));
        long version = Long.parseLong(req.getParameter("version"));
        String action = req.getParameter("action");
        if (action == null || id == null) throw new IllegalArgumentException();
        if (!"joindre".equals(action)) {
            parcours.naviguer(id, version, action, uuid(req.getParameter("choix")),
                    uuid(req.getParameter("annexe")), req.getParameter("informations"));
            return;
        }
        if (req.getContentType() == null || !req.getContentType().startsWith("multipart/form-data")) {
            throw new DepotRefuse(400, "fichier");
        }
        Part fichier = req.getPart("fichier");
        if (fichier == null) throw new DepotRefuse(400, "fichier");
        try {
            long taille = fichier.getSize();
            if (taille < 1) throw new DepotRefuse(400, "fichier");
            if (taille > StockagePieces.MAX) throw new DepotRefuse(413, "taille");
            String date = req.getParameter("expiration");
            LocalDate expiration = date == null || date.isBlank() ? null : LocalDate.parse(date);
            try (var flux = fichier.getInputStream()) {
                parcours.joindre(id, version, uuid(req.getParameter("type")), expiration,
                        fichier.getSubmittedFileName(), fichier.getContentType(), flux);
            }
        } finally {
            fichier.delete();
        }
    }

    private static UUID uuid(String valeur) {
        return valeur == null || valeur.isBlank() ? null : UUID.fromString(valeur);
    }
}
