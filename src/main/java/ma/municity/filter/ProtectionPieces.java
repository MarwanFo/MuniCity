package ma.municity.filter;

import jakarta.servlet.*;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.*;

import java.io.IOException;

@WebFilter(urlPatterns = {"/pieces/*", "/api/v1/pieces/*"},
        dispatcherTypes = {DispatcherType.REQUEST, DispatcherType.FORWARD, DispatcherType.ASYNC})
public class ProtectionPieces extends HttpFilter {
    @Override
    protected void doFilter(HttpServletRequest req, HttpServletResponse res, FilterChain suite)
            throws IOException, ServletException {
        if (req.isUserInRole("ADMIN")) {
            res.setHeader("Cache-Control", "no-store");
            res.sendError(403);
            return;
        }
        suite.doFilter(req, res);
    }
}
