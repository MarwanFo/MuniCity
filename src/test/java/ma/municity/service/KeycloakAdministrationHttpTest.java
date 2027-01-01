package ma.municity.service;

import jakarta.ejb.SessionContext;
import ma.municity.dto.Administration.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class KeycloakAdministrationHttpTest {
    private HttpClient http;
    private KeycloakAdministration service;

    @BeforeEach
    void setup() {
        http = mock(HttpClient.class);
        service = new KeycloakAdministration("https://identity.example", "portal", "test-secret", false, http);
        service.contexte = mock(SessionContext.class);
        when(service.contexte.getCallerPrincipal()).thenReturn(() -> "admin-demo");
    }

    private HttpResponse<String> response(int status, String body) {
        return new HttpResponse<>() {
            public int statusCode() { return status; }
            public String body() { return body; }
            public HttpRequest request() { return null; }
            public java.util.Optional<HttpResponse<String>> previousResponse() { return java.util.Optional.empty(); }
            public java.net.http.HttpHeaders headers() { return java.net.http.HttpHeaders.of(java.util.Map.of(), (a, b) -> true); }
            public java.util.Optional<javax.net.ssl.SSLSession> sslSession() { return java.util.Optional.empty(); }
            public java.net.URI uri() { return java.net.URI.create("https://identity.example"); }
            public HttpClient.Version version() { return HttpClient.Version.HTTP_1_1; }
        };
    }

    private HttpResponse<String> token() {
        return response(200, "{\"access_token\":\"test-token\"}");
    }

    @Test
    void rechercheCompteOpaqueEtRolesConnusSeulement() throws Exception {
        when(http.send(any(HttpRequest.class), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
                .thenReturn(token(), response(200, "[{\"id\":\"voirie-demo\",\"username\":\"voirie.demo\",\"enabled\":true}]"),
                        response(200, "[{\"name\":\"TECHNICIEN_VOIRIE\"},{\"name\":\"offline_access\"}]"));
        var user = service.chercher("voirie.demo");
        assertEquals("voirie-demo", user.id());
        assertEquals(java.util.Set.of(Role.TECHNICIEN_VOIRIE), user.roles());
        var requests = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http, times(3)).send(requests.capture(), any());
        assertEquals("exact=true&username=voirie.demo", requests.getAllValues().get(1).uri().getQuery());
        assertTrue(requests.getAllValues().get(2).uri().getPath().endsWith("/voirie-demo/role-mappings/realm"));
        assertEquals("Bearer test-token", requests.getAllValues().get(2).headers().firstValue("Authorization").orElseThrow());
    }

    @Test
    void compteAbsentEtCompteTechniqueSontRefuses() throws Exception {
        for (String body : List.of("[]", "[{\"id\":\"system\",\"username\":\"service-account-app\"}]")) {
            reset(http);
            when(http.send(any(HttpRequest.class), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
                    .thenReturn(token(), response(200, body));
            var error = assertThrows(AdministrationRefusee.class, () -> service.chercher("agent"));
            assertEquals(body.equals("[]") ? 404 : 403, error.statut());
            verify(http, times(2)).send(any(), any());
        }
    }

    @Test
    void creationActivationEtAttributionPuisRetraitDeRole() throws Exception {
        when(http.send(any(HttpRequest.class), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
                .thenReturn(token(), response(201, ""));
        service.creer("nouveau");
        var requests = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http, times(2)).send(requests.capture(), any());
        assertEquals("POST", requests.getValue().method());
        for (boolean grant : List.of(true, false)) {
            reset(http);
            when(http.send(any(HttpRequest.class), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
                    .thenReturn(token(), response(200, "{\"username\":\"agent\"}"),
                            response(200, "{\"id\":\"role-id\"}"), response(204, ""));
            service.changerRole("agent-id", Role.INSTRUCTEUR, grant);
            verify(http, times(4)).send(requests.capture(), any());
            assertEquals(grant ? "POST" : "DELETE", requests.getValue().method());
        }
        reset(http);
        when(http.send(any(HttpRequest.class), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
                .thenReturn(token(), response(200, "{\"username\":\"agent\"}"), response(204, ""));
        service.activer("agent-id", true);
        verify(http, times(3)).send(requests.capture(), any());
        assertEquals("PUT", requests.getValue().method());
    }

    @Test
    void erreursFournisseurNeDivulguentPasLaReponse() throws Exception {
        for (int status : List.of(400, 403, 404, 409, 500)) {
            reset(http);
            when(http.send(any(HttpRequest.class), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
                    .thenReturn(token(), response(status, "private-provider-details"));
            var error = assertThrows(AdministrationRefusee.class, () -> service.creer("agent"));
            assertEquals(status == 500 ? 503 : status, error.statut());
            assertFalse(error.getMessage().contains("private-provider-details"));
        }
    }

    @Test
    void panneReponseInvalideEtInterruption() throws Exception {
        when(http.send(any(HttpRequest.class), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
                .thenThrow(new IOException("private-network-details"));
        assertEquals(503, assertThrows(AdministrationRefusee.class, () -> service.creer("agent")).statut());
        reset(http);
        when(http.send(any(HttpRequest.class), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
                .thenReturn(response(200, "not-json"));
        assertEquals(503, assertThrows(AdministrationRefusee.class, () -> service.creer("agent")).statut());
        reset(http);
        when(http.send(any(HttpRequest.class), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
                .thenThrow(new InterruptedException());
        try {
            assertEquals(503, assertThrows(AdministrationRefusee.class, () -> service.creer("agent")).statut());
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void configurationEtIdentifiantsInvalidesNeDeclenchentAucunAppel() {
        for (String base : List.of("http://identity.example", "http://keycloak:8080")) {
            var invalid = new KeycloakAdministration(base, "portal", "test", false, http);
            assertEquals(503, assertThrows(AdministrationRefusee.class, () -> invalid.creer("agent")).statut());
        }
        assertEquals(400, assertThrows(AdministrationRefusee.class, () -> service.activer("../admin", true)).statut());
        verifyNoInteractions(http);
    }
}
