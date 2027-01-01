package ma.municity.controller;

import jakarta.annotation.security.DeclareRoles;
import jakarta.ejb.EJB;
import jakarta.json.Json;
import jakarta.json.JsonObject;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.*;
import ma.municity.dto.ApercuDemande;
import ma.municity.filter.SecuriteWeb;
import ma.municity.service.AccesDemandes;

import java.io.IOException;
import java.util.List;

@WebServlet({"/demandes/*", "/api/v1/demandes/*"})
@DeclareRoles({"CITOYEN", "INSTRUCTEUR", "AGENT_GUICHET", "RESPONSABLE_SERVICE", "REGISSEUR",
        "TECHNICIEN_VOIRIE", "ADMIN"})
public class DemandesServlet extends HttpServlet {
    @EJB
    AccesDemandes acces;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        String chemin = req.getPathInfo();
        boolean liste = chemin == null || chemin.equals("/");
        List<ApercuDemande> lignes;
        if (liste) {
            lignes = acces.liste();
        } else {
            ApercuDemande fiche = acces.consulter(chemin.substring(1));
            if (fiche == null) {
                // Même réponse pour un numéro absent et pour un numéro appartenant à un tiers.
                SecuriteWeb.refuser(res, req.getServletPath(), 403);
                return;
            }
            lignes = List.of(fiche);
        }
        if (req.getServletPath().startsWith("/api/")) {
            res.setContentType("application/json");
            var resultat = Json.createArrayBuilder();
            lignes.forEach(d -> resultat.add(json(d)));
            res.getWriter().write(liste ? resultat.build().toString() : resultat.build().getFirst().toString());
        } else {
            req.setAttribute("liste", liste);
            req.setAttribute("demandes", lignes);
            req.getRequestDispatcher("/WEB-INF/demandes.jsp").forward(req, res);
        }
    }

    private static JsonObject json(ApercuDemande d) {
        var objet = Json.createObjectBuilder().add("numero", d.numero()).add("fraisMad", d.frais());
        if (d.demarche() != null) objet.add("demarche", d.demarche()).add("statut", d.statut());
        return objet.build();
    }
}
