package ma.municity.filter;

import jakarta.servlet.*;
import jakarta.servlet.http.*;

import java.io.IOException;
import java.util.UUID;
import java.util.logging.Logger;

public class JournalHttp extends HttpFilter {
    private static final Logger LOG = Logger.getLogger(JournalHttp.class.getName());

    @Override
    protected void doFilter(HttpServletRequest req, HttpServletResponse res, FilterChain suite)
            throws IOException, ServletException {
        String id = req.getHeader("X-Correlation-ID");
        if (id == null || !id.matches("[A-Za-z0-9._-]{1,64}")) id = UUID.randomUUID().toString();
        res.setHeader("X-Correlation-ID", id);
        String auteur = req.getUserPrincipal() == null ? "anonymous" : req.getUserPrincipal().getName();
        String chemin = champ(req.getRequestURI().replaceAll(";[^/]*", ""));
        int statut = 500;
        try {
            suite.doFilter(req, res);
            statut = res.getStatus();
        } finally {
            // Jamais de paramètres, de cookies, de corps ni de jetons OIDC.
            String ligne = """
                    {"event":"http","status":%d,"method":"%s","path":"%s","sub":"%s","ip":"%s","correlation":"%s"}"""
                    .formatted(statut, champ(req.getMethod()), chemin, champ(auteur),
                            champ(req.getRemoteAddr()), champ(res.getHeader("X-Correlation-ID")));
            if (statut >= 400) LOG.warning(ligne);
            else LOG.info(ligne);
        }
    }

    private static String champ(String valeur) {
        if (valeur == null) return "";
        return valeur.substring(0, Math.min(180, valeur.length())).replaceAll("[^a-zA-Z0-9_./:-]", "_");
    }
}
