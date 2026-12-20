package ma.municity.security;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.*;

import java.io.IOException;

@WebServlet("/deconnexion")
public class DeconnexionServlet extends HttpServlet {
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res) throws IOException, ServletException {
        req.logout();
        HttpSession session = req.getSession(false);
        if (session != null) session.invalidate();
        if (!res.isCommitted()) res.sendRedirect(req.getContextPath() + "/");
    }
}
