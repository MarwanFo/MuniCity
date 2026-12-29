package ma.municity.controller;

import jakarta.annotation.security.DeclareRoles;
import jakarta.ejb.EJB;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.*;
import ma.municity.service.InstructionService;
import ma.municity.service.InstructionService.Refus;

import java.io.IOException;
import java.util.UUID;

@WebServlet("/instruction")
@DeclareRoles({"INSTRUCTEUR","AGENT_GUICHET","ADMIN","REGISSEUR"})
public class InstructionServlet extends HttpServlet {
    @EJB
    InstructionService service;

    private boolean autoriser(HttpServletRequest req, HttpServletResponse res) throws IOException {
        res.setHeader("Cache-Control","no-store");
        if (req.getUserPrincipal()==null) {
            res.sendError(401);
            return false;
        }
        boolean instructeur = req.isUserInRole("INSTRUCTEUR");
        boolean guichet = req.isUserInRole("AGENT_GUICHET");
        if ((!instructeur && !guichet) || req.isUserInRole("ADMIN") || req.isUserInRole("REGISSEUR")) {
            res.sendError(403);
            return false;
        }
        req.setAttribute("instructeur", instructeur);
        req.setAttribute("guichet", guichet);
        return true;
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException, ServletException {
        if (!autoriser(req,res)) return;
        var session = req.getSession();
        if (session.getAttribute("portail.csrf")==null)
            session.setAttribute("portail.csrf",UUID.randomUUID().toString());
        req.setAttribute("jetonPortail",session.getAttribute("portail.csrf"));
        if (req.getAttribute("lang")==null)
            req.setAttribute("lang","en".equals(req.getParameter("lang")) ? "en" : "fr");
        if (req.isUserInRole("INSTRUCTEUR")) req.setAttribute("dossiers",service.mesDossiers());
        req.getRequestDispatcher("/WEB-INF/instruction.jsp").forward(req,res);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res) throws IOException, ServletException {
        req.setCharacterEncoding("UTF-8");
        if (!autoriser(req,res)) return;
        var session = req.getSession(false);
        String token = req.getParameter("csrf");
        if (session==null || token==null || !token.equals(session.getAttribute("portail.csrf"))) {
            res.sendError(403);
            return;
        }
        String numero = req.getParameter("numero");
        String texte = req.getParameter("texte");
        try {
            if (numero==null || !numero.matches("[A-Za-z0-9_-]{1,64}")) throw new Refus(400,"invalide");
            String role = "absence".equals(req.getParameter("action")) ? "AGENT_GUICHET" : "INSTRUCTEUR";
            if (!req.isUserInRole(role)) throw new Refus(403,"interdit");
            switch (String.valueOf(req.getParameter("action"))) {
                case "prendre" -> service.prendre(numero);
                case "avis" -> service.avis(numero,req.getParameter("service"),texte);
                case "proposer" -> service.proposer(numero,req.getParameter("choix"),texte);
                case "absence" -> service.absence(UUID.fromString(numero));
                default -> throw new Refus(400,"invalide");
            }
            session.setAttribute("instruction.succes",true);
            res.setStatus(303);
            res.setHeader("Location",req.getContextPath()+"/instruction?lang="
                    + ("en".equals(req.getParameter("lang")) ? "en" : "fr"));
            return;
        } catch (Refus e) {
            res.setStatus(e.statut);
            req.setAttribute("erreur",e.getMessage());
        } catch (IllegalArgumentException e) {
            res.setStatus(400);
            req.setAttribute("erreur","invalide");
        }
        doGet(req,res);
    }
}
