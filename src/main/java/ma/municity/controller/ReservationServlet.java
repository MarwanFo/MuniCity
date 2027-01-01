package ma.municity.controller;

import jakarta.ejb.EJB;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import ma.municity.service.ReservationRefusee;
import ma.municity.service.ReservationService;

import java.io.IOException;
import java.security.Principal;
import java.util.UUID;

@WebServlet("/rendez-vous")
public class ReservationServlet extends HttpServlet {
    private static final String TOKEN = "reservation.csrf";

    @EJB
    ReservationService service;

    // B04 doit fournir le sub Keycloak comme nom du principal authentifié.
    private UUID citoyen(HttpServletRequest request) {
        Principal principal = request.getUserPrincipal();
        return principal == null ? null : service.citoyenId(principal.getName());
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        UUID citoyen = citoyen(request);
        String reference = request.getParameter("reservation");
        if (reference != null) {
            UUID id = identifiant(reference);
            UUID creneau = citoyen == null || id == null ? null : service.creneauReserve(id, citoyen);
            if (creneau == null) {
                response.sendError(404);
                return;
            }
            request.setAttribute("confirmation", id);
            request.setAttribute("creneauReserve", creneau);
        }
        afficher(request, response, citoyen);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        UUID citoyen = citoyen(request);
        HttpSession session = request.getSession(false);
        if (citoyen == null || session == null || !(session.getAttribute(TOKEN) instanceof String token)
                || !token.equals(request.getParameter("csrf"))) {
            response.sendError(403);
            return;
        }
        UUID creneau = identifiant(request.getParameter("creneau"));
        if (creneau == null) {
            response.sendError(400);
            return;
        }
        try {
            UUID reservation = service.reserver(citoyen, creneau);
            response.setStatus(HttpServletResponse.SC_SEE_OTHER);
            response.setHeader("Location", request.getContextPath() + "/rendez-vous?reservation=" + reservation);
        } catch (ReservationRefusee refus) {
            response.setStatus(switch (refus.getMotif()) {
                case CRENEAU_INCONNU, CITOYEN_INCONNU -> 404;
                default -> 409;
            });
            request.setAttribute("erreur", refus.getMessage());
            afficher(request, response, citoyen);
        }
    }

    private void afficher(HttpServletRequest request, HttpServletResponse response, UUID citoyen)
            throws ServletException, IOException {
        response.setHeader("Cache-Control", "no-store");
        if (citoyen != null) {
            HttpSession session = request.getSession();
            if (session.getAttribute(TOKEN) == null) {
                session.setAttribute(TOKEN, UUID.randomUUID().toString());
            }
            request.setAttribute("csrf", session.getAttribute(TOKEN));
        }
        request.setAttribute("creneaux", service.creneauxAVenir(citoyen));
        request.getRequestDispatcher("/WEB-INF/reservation.jsp").forward(request, response);
    }

    private static UUID identifiant(String valeur) {
        try {
            return valeur == null || valeur.length() != 36 ? null : UUID.fromString(valeur);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
