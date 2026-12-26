package ma.municity.security;

import jakarta.servlet.annotation.HttpConstraint;
import jakarta.servlet.annotation.ServletSecurity;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.*;

import java.io.IOException;

@WebServlet(name = "ConnexionOidc", urlPatterns = "/connexion")
@ServletSecurity(@HttpConstraint(rolesAllowed = {"CITOYEN", "AGENT_GUICHET", "INSTRUCTEUR",
        "TECHNICIEN_VOIRIE", "REGISSEUR", "RESPONSABLE_SERVICE", "ADMIN"}))
public class ConnexionServlet extends HttpServlet {
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {
        if (req.getUserPrincipal() == null) {
            res.sendError(401);
            return;
        }
        req.getSession();
        req.changeSessionId();
        res.sendRedirect(req.getContextPath() + "/");
    }
}
