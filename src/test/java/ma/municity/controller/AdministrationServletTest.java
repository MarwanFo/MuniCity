package ma.municity.controller;

import jakarta.annotation.security.RolesAllowed;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.*;
import ma.municity.dto.Administration.*;
import ma.municity.service.AdministrationRefusee;
import ma.municity.service.KeycloakAdministration;
import ma.municity.service.ReferentielService;
import org.junit.jupiter.api.*;

import java.math.BigDecimal;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdministrationServletTest {
    private final HttpServletRequest req = mock(HttpServletRequest.class);
    private final HttpServletResponse res = mock(HttpServletResponse.class);
    private final HttpSession session = mock(HttpSession.class);
    private final RequestDispatcher jsp = mock(RequestDispatcher.class);
    private final AdministrationServlet servlet = new AdministrationServlet();
    private final Map<String, String> champs = new HashMap<>();
    private final UUID id = UUID.randomUUID();

    @BeforeEach
    void initialiser() {
        servlet.referentiel = mock(ReferentielService.class);
        servlet.identites = mock(KeycloakAdministration.class);
        when(req.getUserPrincipal()).thenReturn(() -> "test");
        when(req.isUserInRole("ADMIN")).thenReturn(true);
        when(req.getSession()).thenReturn(session);
        when(req.getContextPath()).thenReturn("/municity");
        when(req.getRequestDispatcher("/WEB-INF/admin.jsp")).thenReturn(jsp);
        when(req.getParameter(anyString())).thenAnswer(a -> champs.get(a.getArgument(0, String.class)));
        when(req.getMethod()).thenReturn("GET");
    }

    private void post(String section, String action) {
        when(req.getMethod()).thenReturn("POST");
        when(req.getPathInfo()).thenReturn("/" + section);
        when(session.getAttribute("admin.csrf")).thenReturn("test-csrf");
        champs.put("csrf", "test-csrf");
        champs.put("action", action);
    }

    @Test
    void interditSansAuthentificationOuSansRole() throws Exception {
        when(req.isUserInRole("ADMIN")).thenReturn(false);
        servlet.service(req, res);
        verify(res).sendError(403);
        when(req.getUserPrincipal()).thenReturn(null);
        servlet.service(req, res);
        verify(res).sendError(401);
        verifyNoInteractions(servlet.identites, servlet.referentiel);
        for (Class<?> type : List.of(ReferentielService.class, KeycloakAdministration.class)) {
            assertArrayEquals(new String[]{"ADMIN"}, type.getAnnotation(RolesAllowed.class).value());
        }
    }

    @Test
    void interditSansJetonEtAvecRoleTechnique() throws Exception {
        post("utilisateurs", "attribuer");
        champs.put("id", id.toString());
        champs.put("role", "realm-admin");
        champs.remove("csrf");
        servlet.service(req, res);
        verify(res).sendError(403);
        champs.put("csrf", "test-csrf");
        servlet.service(req, res);
        verify(res).sendError(400);
        verifyNoInteractions(servlet.identites);
    }

    @Test
    void afficheFicheEtGenereJeton() throws Exception {
        Annexe annexe = new Annexe(id, "A", "Nord", "rue", "ville", "50000", true, 2);
        when(servlet.referentiel.annexes()).thenReturn(List.of(annexe));
        champs.put("edit", id.toString());
        servlet.service(req, res);
        verify(session).setAttribute(eq("admin.csrf"), anyString());
        verify(req).setAttribute("fiche", annexe);
        verify(jsp).forward(req, res);
    }

    @Test
    void gereRoleDuCompteTrouve() throws Exception {
        post("utilisateurs", "chercher");
        champs.put("login", "agent-test");
        String compteId = "instructeur-demo";
        var compte = new Utilisateur(compteId, "agent-test", true, Set.of());
        when(servlet.identites.chercher("agent-test")).thenReturn(compte);
        servlet.service(req, res);
        verify(req).setAttribute("compte", compte);
        champs.put("id", compteId);
        champs.put("role", "INSTRUCTEUR");
        for (String action : List.of("attribuer", "retirer", "desactiver", "activer")) {
            champs.put("action", action);
            servlet.service(req, res);
        }
        verify(servlet.identites).changerRole(compteId, Role.INSTRUCTEUR, true);
        verify(servlet.identites).changerRole(compteId, Role.INSTRUCTEUR, false);
        verify(servlet.identites).activer(compteId, true);
        verify(servlet.identites).activer(compteId, false);
        verify(res, times(4)).sendRedirect("/municity/admin/utilisateurs");
    }

    @Test
    void signaleErreurSansRedirection() throws Exception {
        post("utilisateurs", "creer");
        champs.put("login", "agent");
        doThrow(new AdministrationRefusee(503, "Indisponible")).when(servlet.identites).creer("agent");
        servlet.service(req, res);
        verify(res).setStatus(503);
        verify(req).setAttribute("erreur", "Indisponible");
        verify(jsp).forward(req, res);
        verify(res, never()).sendRedirect(anyString());
    }

    @Test
    void publieEtArchiveUneDemarche() throws Exception {
        post("demarches", "publier");
        champs.putAll(Map.of("code", "A", "nom", "Acte", "service", id.toString(), "jours", "3", "frais", "15.50"));
        servlet.service(req, res);
        verify(servlet.referentiel).publier(null, 0, new Publication("A", "Acte", id, 3, new BigDecimal("15.50"), null, null));
        champs.putAll(Map.of("action", "archiver", "id", id.toString(), "version", "4"));
        servlet.service(req, res);
        verify(servlet.referentiel).archiverDemarche(id, 4);
    }

    @Test
    void modifieEtArchiveAnnexeEtService() throws Exception {
        champs.putAll(Map.of("code", "A", "nom", "Nord", "rue", "Rue", "ville", "Ville", "postal", "50000",
                "id", id.toString(), "version", "1"));
        for (String section : List.of("annexes", "services")) {
            for (String action : List.of("enregistrer", "basculer")) {
                post(section, action);
                servlet.service(req, res);
            }
        }
        verify(servlet.referentiel).enregistrerAnnexe(new Annexe(id, "A", "Nord", "Rue", "Ville", "50000", true, 1));
        verify(servlet.referentiel).enregistrerService(new Service(id, "A", "Nord", true, 1));
        verify(servlet.referentiel).basculerAnnexe(id, 1);
        verify(servlet.referentiel).basculerService(id, 1);
    }
}
