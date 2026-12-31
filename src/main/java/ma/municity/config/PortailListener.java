package ma.municity.config;

import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;

import java.util.Set;
import java.util.stream.Collectors;

@WebListener
public class PortailListener implements ServletContextListener {
    @Override
    public void contextInitialized(ServletContextEvent evenement) {
        var app = evenement.getServletContext();
        // Ne proposer que les modules réellement déployés dans le WAR.
        Set<String> chemins = app.getServletRegistrations().values().stream()
                .flatMap(s -> s.getMappings().stream()).collect(Collectors.toUnmodifiableSet());
        app.setAttribute("connexionDisponible", chemins.contains("/connexion"));
        app.setAttribute("catalogueDisponible", chemins.contains("/demarches/*") || chemins.contains("/demarches"));
        app.setAttribute("compteDisponible", chemins.contains("/mon-compte"));
        app.setAttribute("reservationDisponible", chemins.contains("/rendez-vous"));
        app.setAttribute("financesDisponibles", chemins.contains("/finances/*") && System.getenv("MUNICITY_GATEWAY_URL") != null);
        app.setAttribute("signalementsDisponibles", chemins.contains("/signalements/*") && System.getenv("MUNICITY_GATEWAY_URL") != null);
        app.setAttribute("adminDisponible", chemins.contains("/admin/*"));
    }
}
