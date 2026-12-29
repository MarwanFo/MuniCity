package ma.municity.controller;

import jakarta.annotation.security.DeclareRoles;
import jakarta.ejb.EJB;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.*;
import ma.municity.service.ParcoursService;
import ma.municity.service.PieceRefusee;
import java.io.IOException;
import java.util.UUID;

@WebServlet({"/historique","/delivrance","/document","/verifier"})
@DeclareRoles({"CITOYEN","AGENT_GUICHET","ADMIN","REGISSEUR"})
public class ParcoursServlet extends HttpServlet {
    @EJB
    ParcoursService service;
    @EJB
    ma.municity.service.PaiementsService paiements;

    private static UUID identifiant(String valeur) {
        if (valeur==null || valeur.length()!=36) return null;
        try {
            var id=UUID.fromString(valeur);
            return id.toString().equalsIgnoreCase(valeur) ? id : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private boolean autoriser(HttpServletRequest req,HttpServletResponse res) throws IOException {
        if (req.getUserPrincipal()==null) {
            res.sendError(401);
            return false;
        }
        boolean permis=switch (req.getServletPath()) {
            case "/historique" -> req.isUserInRole("CITOYEN");
            case "/delivrance" -> req.isUserInRole("AGENT_GUICHET");
            case "/document" -> req.isUserInRole("CITOYEN") || req.isUserInRole("AGENT_GUICHET");
            default -> false;
        };
        if (!permis || req.isUserInRole("ADMIN") || req.isUserInRole("REGISSEUR")) {
            res.sendError(403);
            return false;
        }
        return true;
    }

    @Override
    protected void doGet(HttpServletRequest req,HttpServletResponse res) throws IOException,ServletException {
        res.setHeader("Cache-Control","no-store");
        res.setHeader("Referrer-Policy","no-referrer");
        res.setHeader("X-Content-Type-Options","nosniff");
        if (req.getAttribute("lang")==null)
            req.setAttribute("lang","en".equals(req.getParameter("lang")) ? "en" : "fr");
        String ip=req.getRemoteAddr();
        if ("/verifier".equals(req.getServletPath())) {
            res.setHeader("X-Robots-Tag","noindex, nofollow");
            String saisie=req.getParameter("code");
            UUID code=identifiant(saisie);
            var verification=code==null ? null : service.verifier(code,ip);
            if (saisie!=null && verification==null) res.setStatus(404);
            req.setAttribute("verification",verification);
            req.getRequestDispatcher("/WEB-INF/verifier.jsp").forward(req,res);
            return;
        }
        if (!autoriser(req,res)) return;
        switch (req.getServletPath()) {
            case "/document" -> {
                UUID id=identifiant(req.getParameter("id"));
                try {
                    var pdf=id==null ? null : service.telecharger(id,ip);
                    if (pdf==null) {
                        res.sendError(403);
                        return;
                    }
                    res.setContentType("application/pdf");
                    res.setHeader("Content-Disposition","attachment; filename=\""+pdf.numero()+".pdf\"");
                    res.setContentLength(pdf.contenu().length);
                    res.getOutputStream().write(pdf.contenu());
                } catch (PieceRefusee e) {
                    res.sendError(e.statut());
                }
                return;
            }
            case "/delivrance" -> {
                var session=req.getSession();
                if (session.getAttribute("portail.csrf")==null)
                    session.setAttribute("portail.csrf",UUID.randomUUID().toString());
                req.setAttribute("jetonPortail",session.getAttribute("portail.csrf"));
                req.setAttribute("delivrance",true);
                req.setAttribute("dossiers",service.guichet(ip));
            }
            case "/historique" -> {
                req.setAttribute("paiementsIndisponibles",!paiements.actualiser(ip));
                req.setAttribute("lignes",service.historique(ip));
            }
            default -> { res.sendError(404); return; }
        }
        req.getRequestDispatcher("/WEB-INF/parcours.jsp").forward(req,res);
    }

    @Override
    protected void doPost(HttpServletRequest req,HttpServletResponse res) throws IOException {
        res.setHeader("Cache-Control","no-store");
        if (!"/delivrance".equals(req.getServletPath())) {
            res.sendError(405);
            return;
        }
        if (!autoriser(req,res)) return;
        var session=req.getSession(false);
        String csrf=req.getParameter("csrf");
        if (csrf==null || session==null || !csrf.equals(session.getAttribute("portail.csrf"))) {
            res.sendError(403);
            return;
        }
        String numero=req.getParameter("numero");
        if (numero==null || !numero.matches("[A-Za-z0-9_-]{1,64}")) {
            res.sendError(400);
            return;
        }
        try {
            UUID id=service.delivrer(numero,req.getRemoteAddr());
            if (id==null) {
                res.sendError(403);
                return;
            }
            res.setStatus(303);
            res.setHeader("Location",req.getContextPath()+"/document?id="+id);
        } catch (PieceRefusee e) {
            res.sendError(e.statut());
        }
    }
}
