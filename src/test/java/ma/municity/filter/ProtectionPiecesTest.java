package ma.municity.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.*;

class ProtectionPiecesTest {
    @Test
    void refuseAdministrateurMemeSiAutreRoleEtLaisseLeControleMetierAuxAutres() throws Exception {
        var req = mock(HttpServletRequest.class);
        var res = mock(HttpServletResponse.class);
        var suite = mock(FilterChain.class);
        when(req.isUserInRole("CITOYEN")).thenReturn(true);
        when(req.isUserInRole("ADMIN")).thenReturn(true);
        var filtre = new ProtectionPieces();
        filtre.doFilter(req, res, suite);
        verify(res).sendError(403);
        verifyNoInteractions(suite);
        when(req.isUserInRole("ADMIN")).thenReturn(false);
        filtre.doFilter(req, res, suite);
        verify(suite).doFilter(req, res);
    }
}
