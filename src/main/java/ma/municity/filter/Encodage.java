package ma.municity.filter;

import jakarta.servlet.*;
import jakarta.servlet.http.*;

import java.io.IOException;
import java.util.Locale;

public class Encodage extends HttpFilter {
    @Override
    protected void doFilter(HttpServletRequest req, HttpServletResponse res, FilterChain suite)
            throws IOException, ServletException {
        req.setCharacterEncoding("UTF-8");
        res.setCharacterEncoding("UTF-8");
        String choix = req.getParameter("lang");
        HttpSession session = req.getSession(false);
        if ("GET".equals(req.getMethod()) && ("fr".equals(choix) || "en".equals(choix))) {
            session = req.getSession();
            session.setAttribute("lang", choix);
        }
        String langue = session != null && "en".equals(session.getAttribute("lang")) ? "en" : "fr";
        req.setAttribute("lang", langue);
        res.setLocale(Locale.forLanguageTag(langue));
        suite.doFilter(req, res);
    }
}
