package ma.municity.audit;

import jakarta.ejb.EJB;
import jakarta.inject.Inject;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.*;
import ma.municity.config.Correlation;
import java.io.IOException;
import java.util.List;

public class FiltreAudit extends HttpFilter {
    @EJB
    EcritureAudit journal;
    @Inject
    ContexteAudit contexte;
    @Inject
    Correlation correlation;

    @Override
    protected void doFilter(HttpServletRequest req,HttpServletResponse res,FilterChain suite)
            throws IOException,ServletException {
        correlation.reprendre(res.getHeader("X-Correlation-ID"));
        var principal=req.getUserPrincipal();
        contexte.ouvrir(principal==null ? "ANONYME" : principal.getName(),req.getRemoteAddr(),correlation.id());
        try {
            suite.doFilter(req,res);
        } finally {
            if (res.getStatus()>=400 && !contexte.refusTrace()) {
                String type=switch(req.getServletPath()) {
                    case "/pieces" -> "piece";
                    case "/document","/delivrance" -> "document";
                    case "/demandes","/api/v1/demandes","/instruction","/decisions","/historique",
                         "/delais","/depot","/completude","/recherche" -> "demande";
                    case "/audit","/audit.csv" -> "journal";
                    default -> "";
                };
                if (!type.isEmpty()) {
                    String path=req.getPathInfo();
                    String ref=path!=null && path.startsWith("/") ? path.substring(1)
                            : "/document".equals(req.getServletPath()) ? req.getParameter("id") : null;
                    journal.tracer("HTTP_"+res.getStatus(),type,List.of(EcritureAudit.reference(ref)),
                            res.getStatus()>=500 ? "ERREUR" : "REFUS");
                }
            }
        }
    }
}
