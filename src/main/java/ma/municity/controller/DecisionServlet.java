package ma.municity.controller;

import jakarta.annotation.security.DeclareRoles;
import jakarta.ejb.EJB;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import ma.municity.service.DecisionService;
import ma.municity.service.DecisionService.Resultat;

import java.io.IOException;
import java.util.UUID;

@WebServlet("/decisions")
@DeclareRoles({"RESPONSABLE_SERVICE","INSTRUCTEUR","CITOYEN","ADMIN","REGISSEUR"})
public class DecisionServlet extends HttpServlet {
    @EJB
    DecisionService service;

    private boolean autoriser(HttpServletRequest req, HttpServletResponse res) throws IOException {
        res.setHeader("Cache-Control","no-store");
        res.setHeader("Referrer-Policy","no-referrer");
        if (req.getUserPrincipal()==null) {
            res.sendError(401);
            return false;
        }
        boolean chef=req.isUserInRole("RESPONSABLE_SERVICE");
        boolean agent=chef || req.isUserInRole("INSTRUCTEUR");
        if (req.isUserInRole("ADMIN") || req.isUserInRole("REGISSEUR")
                || agent==req.isUserInRole("CITOYEN")) {
            res.sendError(403);
            return false;
        }
        req.setAttribute("chef",chef);
        req.setAttribute("agent",agent);
        if (req.getAttribute("lang")==null)
            req.setAttribute("lang","en".equals(req.getParameter("lang")) ? "en" : "fr");
        return true;
    }

    @Override
    protected void doGet(HttpServletRequest req,HttpServletResponse res) throws IOException,ServletException {
        if (!autoriser(req,res)) return;
        var session=req.getSession();
        if (session.getAttribute("portail.csrf")==null)
            session.setAttribute("portail.csrf",UUID.randomUUID().toString());
        req.setAttribute("jetonPortail",session.getAttribute("portail.csrf"));
        if (!req.isUserInRole("CITOYEN")) req.setAttribute("mandats",service.mandats());
        req.setAttribute("lignes",service.dossiers());
        req.getRequestDispatcher("/WEB-INF/decisions.jsp").forward(req,res);
    }

    @Override
    protected void doPost(HttpServletRequest req,HttpServletResponse res) throws IOException,ServletException {
        req.setCharacterEncoding("UTF-8");
        if (!autoriser(req,res)) return;
        var session=req.getSession(false);
        String csrf=req.getParameter("csrf");
        if (req.isUserInRole("CITOYEN") || session==null || csrf==null
                || !csrf.equals(session.getAttribute("portail.csrf"))) {
            res.sendError(403);
            return;
        }
        Resultat resultat;
        String ip=req.getRemoteAddr();
        String id=String.valueOf(req.getParameter("id"));
        try {
            resultat=switch (String.valueOf(req.getParameter("action"))) {
                case "rattacher" -> service.rattacher(req.getParameter("numero"),ip);
                case "inviter" -> service.inviter(req.getParameter("sujet"),Integer.parseInt(req.getParameter("jours")),ip);
                case "accepter" -> service.accepter(UUID.fromString(id),ip);
                case "revoquer" -> service.revoquer(UUID.fromString(id),ip);
                case "signer" -> service.signer(req.getParameter("numero"),req.getParameter("nature"),
                        req.getParameter("motif"),ip);
                default -> new Resultat(400,"invalide");
            };
        } catch (IllegalArgumentException e) {
            resultat=new Resultat(400,"invalide");
        }
        if (resultat.statut()==200) {
            session.setAttribute("decision.succes",resultat.cle());
            res.setStatus(303);
            res.setHeader("Location",req.getContextPath()+"/decisions?lang="+req.getAttribute("lang"));
        } else {
            req.setAttribute("erreur",resultat.cle());
            res.setStatus(resultat.statut());
            doGet(req,res);
        }
    }
}
