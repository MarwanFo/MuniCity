package ma.municity.filter;

import jakarta.inject.Inject;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import ma.municity.config.Correlation;

import java.io.IOException;

@WebFilter("/*")
public class CorrelationFilter extends HttpFilter {

    private static final String ENTETE = "X-Correlation-ID";

    @Inject
    Correlation correlation;

    @Override
    protected void doFilter(HttpServletRequest requete, HttpServletResponse reponse, FilterChain suite)
            throws IOException, ServletException {
        correlation.reprendre(requete.getHeader(ENTETE));
        reponse.setHeader(ENTETE, correlation.id());
        suite.doFilter(requete, reponse);
    }
}
