package ma.municity.controller;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;

import java.io.IOException;
import java.security.Principal;

// Uniquement dans la copie du WAR utilisée par ReservationNavigateur.
@WebFilter("/*")
public class IdentiteGuichetTest implements Filter {
    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        chain.doFilter(new Requete((HttpServletRequest) request), response);
    }

    public static class Requete extends HttpServletRequestWrapper {
        public Requete(HttpServletRequest request) {
            super(request);
        }

        @Override
        public Principal getUserPrincipal() {
            return () -> System.getenv("MUNICITY_TEST_SUB");
        }
    }
}
