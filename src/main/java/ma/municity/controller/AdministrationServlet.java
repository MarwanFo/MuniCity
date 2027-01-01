package ma.municity.controller;

import jakarta.annotation.security.DeclareRoles;
import jakarta.ejb.EJB;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.*;
import ma.municity.dto.Administration.*;
import ma.municity.service.AdministrationRefusee;
import ma.municity.service.KeycloakAdministration;
import ma.municity.service.ReferentielService;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.*;

@DeclareRoles("ADMIN")
@WebServlet("/admin/*")
public class AdministrationServlet extends HttpServlet {
    private static final String CSRF = "admin.csrf";
    private static final String MESSAGE = "admin.message";
    private static final Set<String> SECTIONS = Set.of("annexes", "services", "demarches", "utilisateurs");

    @EJB
    ReferentielService referentiel;
    @EJB
    KeycloakAdministration identites;

    @Override
    protected void service(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        res.setHeader("Cache-Control", "no-store");
        if (req.getUserPrincipal() == null || !req.isUserInRole("ADMIN")) {
            res.sendError(req.getUserPrincipal() == null ? 401 : 403);
            return;
        }
        String chemin = req.getPathInfo();
        String section = chemin == null || chemin.equals("/") ? "annexes" : chemin.substring(1);
        if (!SECTIONS.contains(section)) {
            res.sendError(404);
            return;
        }
        req.setCharacterEncoding("UTF-8");
        HttpSession session = req.getSession();
        String jeton = (String) session.getAttribute(CSRF);
        if ("POST".equals(req.getMethod())) {
            if (jeton == null || !jeton.equals(req.getParameter("csrf"))) {
                res.sendError(403);
                return;
            }
        } else if ("GET".equals(req.getMethod())) {
            if (jeton == null) {
                jeton = UUID.randomUUID().toString();
                session.setAttribute(CSRF, jeton);
            }
            req.setAttribute("message", session.getAttribute(MESSAGE));
            session.removeAttribute(MESSAGE);
        } else {
            res.sendError(405);
            return;
        }
        req.setAttribute("csrf", jeton);
        req.setAttribute("section", section);
        try {
            if ("POST".equals(req.getMethod())) {
                if (section.equals("utilisateurs") && "chercher".equals(req.getParameter("action"))) {
                    req.setAttribute("compte", identites.chercher(req.getParameter("login")));
                } else {
                    modifier(req, section);
                    session.setAttribute(MESSAGE, "Modification enregistrée.");
                    res.sendRedirect(req.getContextPath() + "/admin/" + section);
                    return;
                }
            }
            charger(req, section);
        } catch (AdministrationRefusee refus) {
            res.setStatus(refus.statut());
            req.setAttribute("erreur", refus.getMessage());
            charger(req, section);
        } catch (IllegalArgumentException e) {
            res.sendError(400);
            return;
        }
        req.getRequestDispatcher("/WEB-INF/admin.jsp").forward(req, res);
    }

    private void charger(HttpServletRequest req, String section) {
        String edit = req.getParameter("edit");
        switch (section) {
            case "annexes" -> {
                var liste = referentiel.annexes();
                req.setAttribute("annexes", liste);
                liste.stream().filter(a -> a.id().toString().equals(edit)).findFirst()
                        .ifPresent(a -> req.setAttribute("fiche", a));
            }
            case "services" -> {
                var liste = referentiel.services();
                req.setAttribute("services", liste);
                liste.stream().filter(s -> s.id().toString().equals(edit)).findFirst()
                        .ifPresent(s -> req.setAttribute("fiche", s));
            }
            case "demarches" -> {
                var liste = referentiel.demarches();
                req.setAttribute("demarches", liste);
                req.setAttribute("services", referentiel.services().stream().filter(Service::actif).toList());
                liste.stream().filter(d -> d.id().toString().equals(edit)).findFirst()
                        .ifPresent(d -> req.setAttribute("fiche", d));
            }
            case "utilisateurs" -> req.setAttribute("roles", Role.values());
        }
    }

    private void modifier(HttpServletRequest req, String section) {
        String idTexte = req.getParameter("id");
        boolean avecId = idTexte != null && !idTexte.isBlank();
        UUID id = avecId && !section.equals("utilisateurs") ? UUID.fromString(idTexte) : null;
        long version = id == null || section.equals("utilisateurs") ? 0 : Long.parseLong(req.getParameter("version"));
        String code = req.getParameter("code");
        String nom = req.getParameter("nom");
        String action = section + "/" + req.getParameter("action");
        if (!avecId && !Set.of("annexes/enregistrer", "services/enregistrer", "demarches/publier",
                "utilisateurs/creer").contains(action)) throw new IllegalArgumentException();
        switch (action) {
            case "annexes/enregistrer" -> referentiel.enregistrerAnnexe(new Annexe(id, code, nom,
                    req.getParameter("rue"), req.getParameter("ville"), req.getParameter("postal"), true, version));
            case "annexes/basculer" -> referentiel.basculerAnnexe(id, version);
            case "services/enregistrer" -> referentiel.enregistrerService(new Service(id, code, nom, true, version));
            case "services/basculer" -> referentiel.basculerService(id, version);
            case "demarches/archiver" -> referentiel.archiverDemarche(id, version);
            case "demarches/publier" -> referentiel.publier(id, version, new Publication(code, nom,
                    UUID.fromString(champ(req, "service")), Integer.parseInt(champ(req, "jours")),
                    new BigDecimal(champ(req, "frais")), req.getParameter("obligatoires"), req.getParameter("facultatives")));
            case "utilisateurs/creer" -> identites.creer(req.getParameter("login"));
            case "utilisateurs/activer", "utilisateurs/desactiver" ->
                    identites.activer(idTexte, action.equals("utilisateurs/activer"));
            case "utilisateurs/attribuer", "utilisateurs/retirer" ->
                    identites.changerRole(idTexte, Role.valueOf(champ(req, "role")), action.equals("utilisateurs/attribuer"));
            default -> throw new IllegalArgumentException();
        }
    }

    private static String champ(HttpServletRequest req, String nom) {
        String valeur = req.getParameter(nom);
        if (valeur == null || valeur.length() > 64) throw new IllegalArgumentException();
        return valeur;
    }
}
