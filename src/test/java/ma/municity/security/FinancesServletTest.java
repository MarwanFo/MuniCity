package ma.municity.security;

import jakarta.security.enterprise.identitystore.openid.OpenIdContext;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class FinancesServletTest {
    private FinancesServlet servlet;
    private HttpClient http;
    private HttpServletRequest request;
    private HttpServletResponse response;

    @BeforeEach
    void setup() {
        http = mock(HttpClient.class);
        servlet = new FinancesServlet(http, "https://gateway.example");
        servlet.identity = mock(OpenIdContext.class, RETURNS_DEEP_STUBS);
        request = mock(HttpServletRequest.class);
        response = mock(HttpServletResponse.class);
        when(request.getUserPrincipal()).thenReturn((Principal) () -> "citizen");
        when(servlet.identity.getAccessToken().getToken()).thenReturn("test-token");
    }

    @Test
    void rejectsAnonymousUnknownPathsAndUnauthorizedRoles() throws Exception {
        when(request.getPathInfo()).thenReturn("/taxes/notices");
        when(request.getUserPrincipal()).thenReturn(null);
        servlet.doGet(request, response);
        verify(response).sendError(401);
        verifyNoInteractions(http);

        clearInvocations(response);
        when(request.getUserPrincipal()).thenReturn((Principal) () -> "citizen");
        when(request.getPathInfo()).thenReturn("/admin/realms/municity");
        servlet.doGet(request, response);
        verify(response).sendError(404);
        verifyNoInteractions(http);

        clearInvocations(response);
        when(request.getPathInfo()).thenReturn("/payments");
        servlet.doGet(request, response);
        verify(response).sendError(403);
        verifyNoInteractions(http);
    }

    @Test
    void citizenMayReadButCannotWriteAndExpiredTokenIsRejected() throws Exception {
        when(request.getPathInfo()).thenReturn("/taxes/notices/issue");
        when(request.isUserInRole("CITOYEN")).thenReturn(true);
        servlet.doPost(request, response);
        verify(response).sendError(403);
        clearInvocations(response);
        when(request.getPathInfo()).thenReturn("/taxes/notices");
        when(servlet.identity.getAccessToken().isExpired()).thenReturn(true);
        servlet.doGet(request, response);
        verify(response).sendError(401);
        verifyNoInteractions(http);
    }

    @Test
    void regisseurWritesPaymentsWithCheckedContentTypeAndSize() throws Exception {
        when(request.getPathInfo()).thenReturn("/payments");
        when(request.isUserInRole("REGISSEUR")).thenReturn(true);
        when(request.getContentType()).thenReturn("text/plain");
        servlet.doPost(request, response);
        verify(response).sendError(415);
        clearInvocations(response);

        when(request.getContentType()).thenReturn("application/json");
        when(request.getInputStream()).thenReturn(new jakarta.servlet.ServletInputStream() {
            private final ByteArrayInputStream body = new ByteArrayInputStream(new byte[16385]);
            public int read() { return body.read(); }
            public boolean isFinished() { return body.available() == 0; }
            public boolean isReady() { return true; }
            public void setReadListener(jakarta.servlet.ReadListener listener) { }
        });
        servlet.doPost(request, response);
        verify(response).sendError(413);
        verifyNoInteractions(http);
    }

    @Test
    void authorizedReaderReceivesGatewayReply() throws Exception {
        when(request.getPathInfo()).thenReturn("/taxes/notices");
        when(request.isUserInRole("CITOYEN")).thenReturn(true);
        @SuppressWarnings("unchecked") HttpResponse<java.io.InputStream> upstream = mock(HttpResponse.class);
        when(upstream.statusCode()).thenReturn(200);
        when(upstream.body()).thenReturn(new ByteArrayInputStream("notices".getBytes(StandardCharsets.UTF_8)));
        when(upstream.headers()).thenReturn(java.net.http.HttpHeaders.of(Map.of("Content-Type", java.util.List.of("application/json")), (a,b) -> true));
        when(http.send(any(HttpRequest.class), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<java.io.InputStream>>any()))
                .thenReturn(upstream);
        var output = new java.io.ByteArrayOutputStream();
        when(response.getOutputStream()).thenReturn(new ServletOutputStream() {
            public void write(int value) { output.write(value); }
            public boolean isReady() { return true; }
            public void setWriteListener(WriteListener listener) { }
        });
        servlet.doGet(request, response);
        verify(response).setStatus(200);
        assertEquals("notices", output.toString(StandardCharsets.UTF_8));
        var requestCaptor = org.mockito.ArgumentCaptor.forClass(HttpRequest.class);
        verify(http).send(requestCaptor.capture(), any());
        assertEquals("https://gateway.example/api/v1/taxes/notices", requestCaptor.getValue().uri().toString());
        assertEquals("Bearer test-token", requestCaptor.getValue().headers().firstValue("Authorization").orElseThrow());
    }
}
