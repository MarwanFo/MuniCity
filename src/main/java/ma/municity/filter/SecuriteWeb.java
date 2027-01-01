package ma.municity.filter;

import jakarta.servlet.*;
import jakarta.servlet.http.*;

import java.io.IOException;
import java.net.URI;
import java.util.Set;
import java.util.UUID;

public class SecuriteWeb extends HttpFilter {
    private String origineOidc = "";

    @Override
    public void init() {
        String issuer = System.getenv("MUNICITY_OIDC_ISSUER");
        if (issuer != null && !issuer.isBlank()) {
            URI uri = URI.create(issuer);
            if (uri.getHost() != null && uri.getUserInfo() == null) {
                origineOidc = " " + uri.getScheme() + "://" + uri.getRawAuthority();
            }
        }
    }

    private static final Set<String> DOSSIERS = Set.of("CITOYEN", "INSTRUCTEUR", "AGENT_GUICHET",
            "RESPONSABLE_SERVICE", "REGISSEUR");

    @Override
    protected void doFilter(HttpServletRequest req, HttpServletResponse res, FilterChain suite)
            throws IOException, ServletException {
        res.setHeader("Content-Security-Policy", "default-src 'self'; base-uri 'none'; object-src 'none'; "
                + "frame-ancestors 'none'; form-action 'self'" + origineOidc);
        res.setHeader("X-Frame-Options", "DENY");
        res.setHeader("X-Content-Type-Options", "nosniff");
        res.setHeader("Referrer-Policy", "no-referrer");
        if (req.isSecure()) res.setHeader("Strict-Transport-Security", "max-age=31536000");

        String chemin = req.getServletPath();
        boolean connecte = req.getUserPrincipal() != null;
        boolean dossiers = DOSSIERS.stream().anyMatch(req::isUserInRole);
        boolean prive = switch (chemin) {
            case "/admin", "/mon-compte", "/rendez-vous", "/demandes", "/api/v1/demandes", "/deconnexion", "/signalements" -> true;
            default -> false;
        };
        if (prive || connecte) res.setHeader("Cache-Control", "no-store");
        if (prive && !connecte) {
            refuser(res, chemin, 401);
            return;
        }
        boolean permis = switch (chemin) {
            case "/admin" -> req.isUserInRole("ADMIN");
            case "/mon-compte", "/rendez-vous" -> req.isUserInRole("CITOYEN");
            case "/signalements" -> req.isUserInRole("CITOYEN") || req.isUserInRole("TECHNICIEN_VOIRIE") || req.isUserInRole("ADMIN");
            case "/demandes", "/api/v1/demandes" -> dossiers;
            default -> true;
        };
        if (!permis) {
            refuser(res, chemin, 403);
            return;
        }
        if (!Set.of("GET", "HEAD", "OPTIONS").contains(req.getMethod()) && !chemin.startsWith("/api/")) {
            HttpSession session = req.getSession(false);
            String cle = switch (chemin) {
                case "/rendez-vous" -> "reservation.csrf";
                case "/mon-compte" -> "compte.csrf";
                case "/admin" -> "admin.csrf";
                default -> "portail.csrf";
            };
            String fourni = Set.of("/finances", "/signalements").contains(chemin) ? req.getHeader("X-CSRF-Token") : req.getParameter("csrf");
            if (session == null || !(session.getAttribute(cle) instanceof String token)
                    || !token.equals(fourni)) {
                res.sendError(403);
                return;
            }
        }
        req.setAttribute("connecte", connecte);
        req.setAttribute("voirDemandes", dossiers);
        req.setAttribute("regisseur", req.isUserInRole("REGISSEUR"));
        req.setAttribute("citoyen", req.isUserInRole("CITOYEN"));
        req.setAttribute("instructeur", req.isUserInRole("INSTRUCTEUR"));
        req.setAttribute("responsable", req.isUserInRole("RESPONSABLE_SERVICE"));
        req.setAttribute("guichet", req.isUserInRole("AGENT_GUICHET"));
        req.setAttribute("administrateur", req.isUserInRole("ADMIN"));
        req.setAttribute("technicienVoirie", req.isUserInRole("TECHNICIEN_VOIRIE"));
        if (connecte && !chemin.startsWith("/api/")) {
            HttpSession session = req.getSession();
            if (session.getAttribute("portail.csrf") == null) {
                session.setAttribute("portail.csrf", UUID.randomUUID().toString());
            }
            req.setAttribute("jetonPortail", session.getAttribute("portail.csrf"));
        }
        suite.doFilter(req, res);
    }

    public static void refuser(HttpServletResponse res, String chemin, int statut) throws IOException {
        if (chemin.startsWith("/api/")) {
            res.setStatus(statut);
            res.setContentType("application/json");
            res.getWriter().write(statut == 401 ? "{\"error\":\"unauthenticated\"}" : "{\"error\":\"forbidden\"}");
        } else {
            res.sendError(statut);
        }
    }
}
