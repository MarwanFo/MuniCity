package ma.municity.controller;

import jakarta.annotation.security.DeclareRoles;
import jakarta.ejb.EJB;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.MultipartConfig;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.*;
import ma.municity.service.PieceRefusee;
import ma.municity.service.PieceService;
import ma.municity.service.StockagePieces;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Set;
import java.util.UUID;

@WebServlet("/pieces/*")
@DeclareRoles({"CITOYEN", "INSTRUCTEUR", "RESPONSABLE_SERVICE", "AGENT_GUICHET", "ADMIN", "REGISSEUR"})
@MultipartConfig(fileSizeThreshold = 0, maxFileSize = StockagePieces.MAX + 65536,
        maxRequestSize = StockagePieces.MAX + 65536)
public class PiecesServlet extends HttpServlet {
    private static final String CSRF = "portail.csrf";
    private static final Set<String> ROLES = Set.of("CITOYEN", "INSTRUCTEUR", "RESPONSABLE_SERVICE", "AGENT_GUICHET");

    @EJB
    PieceService service;

    @Override
    protected void service(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        res.setHeader("Cache-Control", "private, no-store");
        res.setHeader("X-Content-Type-Options", "nosniff");
        res.setHeader("Content-Security-Policy", "default-src 'self'; frame-ancestors 'none'; object-src 'none'; base-uri 'none'");
        if (req.getUserPrincipal() == null) {
            res.sendError(401);
            return;
        }
        if (req.isUserInRole("ADMIN") || req.isUserInRole("REGISSEUR") || ROLES.stream().noneMatch(req::isUserInRole)) {
            res.sendError(403);
            return;
        }
        req.setCharacterEncoding("UTF-8");
        String chemin = req.getPathInfo();
        boolean racine = chemin == null || chemin.equals("/");
        try {
            if ("GET".equals(req.getMethod())) {
                if (racine) afficher(req, res);
                else telecharger(chemin.substring(1), res);
            } else if (racine && "POST".equals(req.getMethod())) {
                deposer(req, res);
            } else {
                res.sendError(405);
            }
        } catch (PieceRefusee refus) {
            if (refus.statut() == 403 || !"POST".equals(req.getMethod())) {
                res.sendError(refus.statut());
            } else {
                res.setStatus(refus.statut());
                req.setAttribute("erreurPiece", refus.statut());
                try {
                    afficher(req, res);
                } catch (PieceRefusee autre) {
                    res.sendError(autre.statut());
                }
            }
        }
    }

    private void afficher(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        var session = req.getSession();
        if (session.getAttribute(CSRF) == null) session.setAttribute(CSRF, UUID.randomUUID().toString());
        req.setAttribute("csrfPiece", session.getAttribute(CSRF));
        req.setAttribute("succes", session.getAttribute("pieces.succes"));
        session.removeAttribute("pieces.succes");
        String numero = req.getParameter("demande");
        if (numero != null && !numero.isBlank()) {
            req.setAttribute("dossier", service.ouvrir(numero));
        } else {
            req.setAttribute("demandes", service.demandes());
        }
        req.getRequestDispatcher("/WEB-INF/pieces.jsp").forward(req, res);
    }

    private void deposer(HttpServletRequest req, HttpServletResponse res) throws IOException, ServletException {
        if (!req.isUserInRole("CITOYEN")) throw PieceRefusee.interdite();
        if (req.getContentLengthLong() > StockagePieces.MAX + 65536L) {
            res.sendError(413);
            return;
        }
        if (req.getContentType() == null || !req.getContentType().toLowerCase(java.util.Locale.ROOT)
                .startsWith("multipart/form-data;")) {
            res.sendError(415);
            return;
        }
        Part fichier;
        try {
            fichier = req.getPart("fichier");
        } catch (IllegalStateException e) {
            res.sendError(413);
            return;
        }
        try {
            HttpSession session = req.getSession(false);
            if (session == null || !(session.getAttribute(CSRF) instanceof String jeton)
                    || !jeton.equals(req.getParameter("csrf"))) throw PieceRefusee.interdite();
            if (fichier == null || fichier.getSize() < 1) throw new PieceRefusee(400, "Fichier absent.");
            if (fichier.getSize() > StockagePieces.MAX) throw new PieceRefusee(413, "Fichier trop volumineux.");
            String numero = req.getParameter("demande");
            if (numero == null || !numero.matches("[A-Za-z0-9_-]{1,64}")) throw PieceRefusee.interdite();
            String date = req.getParameter("expiration");
            UUID type;
            LocalDate expiration;
            try {
                type = UUID.fromString(java.util.Objects.toString(req.getParameter("type"), ""));
                expiration = date == null || date.isBlank() ? null : LocalDate.parse(date);
                if (expiration != null && (expiration.getYear() < 1 || expiration.getYear() > 9999)) {
                    throw new PieceRefusee(400, "Date non valide.");
                }
            } catch (IllegalArgumentException | DateTimeParseException e) {
                throw new PieceRefusee(400, "Type ou date non valide.");
            }
            try (var flux = fichier.getInputStream()) {
                service.deposer(numero, type, expiration, fichier.getSubmittedFileName(), fichier.getContentType(), flux);
            }
            session.setAttribute("pieces.succes", true);
            res.setStatus(303);
            res.setHeader("Location", req.getContextPath() + "/pieces?demande=" + numero);
        } finally {
            if (fichier != null) fichier.delete();
        }
    }

    private void telecharger(String reference, HttpServletResponse res) throws IOException {
        UUID id;
        try {
            id = UUID.fromString(reference);
        } catch (IllegalArgumentException e) {
            throw PieceRefusee.interdite();
        }
        var piece = service.telecharger(id);
        res.setContentType(piece.mime());
        res.setHeader("Content-Disposition", "attachment; filename=\"piece-" + id + "." + piece.extension() + "\"");
        res.setContentLength(piece.contenu().length);
        res.getOutputStream().write(piece.contenu());
    }
}
