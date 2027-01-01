package ma.municity.security;

import jakarta.security.enterprise.identitystore.openid.OpenIdContext;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.ReadListener;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SignalementsServletTest {
    private SignalementsServlet servlet;
    private HttpClient http;
    private HttpServletRequest request;
    private HttpServletResponse response;

    @BeforeEach
    void setup() {
        http = mock(HttpClient.class);
        servlet = new SignalementsServlet(http, "https://gateway.example");
        servlet.identity = mock(OpenIdContext.class, RETURNS_DEEP_STUBS);
        request = mock(HttpServletRequest.class);
        response = mock(HttpServletResponse.class);
        when(request.getUserPrincipal()).thenReturn((Principal) () -> "user");
        when(servlet.identity.getAccessToken().getToken()).thenReturn("token");
    }

    @Test
    void rejectsAnonymousUnsafePathsAndUnauthorizedWrites() throws Exception {
        when(request.getPathInfo()).thenReturn("/");
        when(request.getUserPrincipal()).thenReturn(null);
        servlet.doGet(request, response);
        verify(response).sendError(401);
        clearInvocations(response);

        when(request.getUserPrincipal()).thenReturn((Principal) () -> "user");
        when(request.getPathInfo()).thenReturn("/../actuator/env");
        servlet.doGet(request, response);
        verify(response).sendError(404);
        clearInvocations(response);

        when(request.getPathInfo()).thenReturn("/");
        servlet.doGet(request, response);
        verify(response).sendError(403);
        clearInvocations(response);

        when(request.isUserInRole("CITOYEN")).thenReturn(true);
        when(request.getPathInfo()).thenReturn("/12345678-1234-1234-1234-123456789012/resolve");
        servlet.doPost(request, response);
        verify(response).sendError(403);
        verifyNoInteractions(http);
    }

    @Test
    void citizenReadsListAndReceivesGatewayResponse() throws Exception {
        when(request.isUserInRole("CITOYEN")).thenReturn(true);
        when(request.getPathInfo()).thenReturn(null);
        @SuppressWarnings("unchecked") HttpResponse<java.io.InputStream> upstream = mock(HttpResponse.class);
        when(upstream.statusCode()).thenReturn(200);
        when(upstream.body()).thenReturn(new ByteArrayInputStream("[]".getBytes(StandardCharsets.UTF_8)));
        when(upstream.headers()).thenReturn(java.net.http.HttpHeaders.of(Map.of("Content-Type", List.of("application/json")), (a,b) -> true));
        when(http.send(any(HttpRequest.class), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<java.io.InputStream>>any()))
                .thenReturn(upstream);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        when(response.getOutputStream()).thenReturn(new ServletOutputStream() {
            public void write(int value) { output.write(value); }
            public boolean isReady() { return true; }
            public void setWriteListener(WriteListener listener) { }
        });
        servlet.doGet(request, response);
        verify(response).setStatus(200);
        assertEquals("[]", output.toString(StandardCharsets.UTF_8));
        var sent = org.mockito.ArgumentCaptor.forClass(HttpRequest.class);
        verify(http).send(sent.capture(), any());
        assertEquals("https://gateway.example/api/v1/reports", sent.getValue().uri().toString());
    }

    @Test
    void pageGetsPortalMetadataAndExpiredTokenIsRejected() throws Exception {
        when(request.isUserInRole("TECHNICIEN_VOIRIE")).thenReturn(true);
        when(request.getPathInfo()).thenReturn("/ui/index.html");
        when(request.getContextPath()).thenReturn("/municity");
        HttpSession session = mock(HttpSession.class);
        when(request.getSession()).thenReturn(session);
        when(session.getAttribute("portail.csrf")).thenReturn("csrf-token");
        @SuppressWarnings("unchecked") HttpResponse<java.io.InputStream> upstream = mock(HttpResponse.class);
        when(upstream.statusCode()).thenReturn(200);
        when(upstream.body()).thenReturn(new ByteArrayInputStream("<head></head>".getBytes(StandardCharsets.UTF_8)));
        when(upstream.headers()).thenReturn(java.net.http.HttpHeaders.of(Map.of("Content-Type", List.of("text/html")), (a,b) -> true));
        when(http.send(any(HttpRequest.class), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<java.io.InputStream>>any()))
                .thenReturn(upstream);
        var writer = new java.io.StringWriter();
        when(response.getWriter()).thenReturn(new java.io.PrintWriter(writer));
        servlet.doGet(request, response);
        assertTrue(writer.toString().contains("csrf-token"));
        assertTrue(writer.toString().contains("portal-staff\" content=\"true"));
        assertTrue(writer.toString().contains("/municity/signalements"));
        verify(session).setAttribute("signalements.staff", "user");

        clearInvocations(response);
        when(servlet.identity.getAccessToken().isExpired()).thenReturn(true);
        servlet.doGet(request, response);
        verify(response).sendError(401);
    }

    @Test
    void citizenPostForwardsJsonAndRejectsUnsupportedMedia() throws Exception {
        when(request.isUserInRole("CITOYEN")).thenReturn(true);
        when(request.getPathInfo()).thenReturn("/");
        when(request.getContentType()).thenReturn("text/plain");
        servlet.doPost(request, response);
        verify(response).sendError(415);
        clearInvocations(response);

        when(request.getContentType()).thenReturn("application/json");
        byte[] json = "{\"category\":\"VOIRIE\"}".getBytes(StandardCharsets.UTF_8);
        when(request.getInputStream()).thenReturn(new ServletInputStream() {
            private final ByteArrayInputStream body = new ByteArrayInputStream(json);
            public int read() { return body.read(); }
            public boolean isFinished() { return body.available() == 0; }
            public boolean isReady() { return true; }
            public void setReadListener(ReadListener listener) { }
        });
        @SuppressWarnings("unchecked") HttpResponse<java.io.InputStream> upstream = mock(HttpResponse.class);
        when(upstream.statusCode()).thenReturn(201);
        when(upstream.body()).thenReturn(new ByteArrayInputStream("{}".getBytes(StandardCharsets.UTF_8)));
        when(upstream.headers()).thenReturn(java.net.http.HttpHeaders.of(Map.of("Content-Type", List.of("application/json")), (a,b) -> true));
        when(http.send(any(HttpRequest.class), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<java.io.InputStream>>any()))
                .thenReturn(upstream);
        var output = new ByteArrayOutputStream();
        when(response.getOutputStream()).thenReturn(new ServletOutputStream() {
            public void write(int value) { output.write(value); }
            public boolean isReady() { return true; }
            public void setWriteListener(WriteListener listener) { }
        });
        servlet.doPost(request, response);
        verify(response).setStatus(201);
        assertEquals("{}", output.toString(StandardCharsets.UTF_8));
        var sent = org.mockito.ArgumentCaptor.forClass(HttpRequest.class);
        verify(http).send(sent.capture(), any());
        assertEquals("POST", sent.getValue().method());
        assertEquals("application/json", sent.getValue().headers().firstValue("Content-Type").orElseThrow());
    }

    @Test
    void gatewayNetworkFailureReturnsBadGateway() throws Exception {
        when(request.isUserInRole("CITOYEN")).thenReturn(true);
        when(request.getPathInfo()).thenReturn("/");
        when(http.send(any(HttpRequest.class), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<java.io.InputStream>>any()))
                .thenThrow(new IOException("offline"));
        servlet.doGet(request, response);
        verify(response).sendError(502);
    }
}
