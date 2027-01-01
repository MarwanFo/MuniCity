package ma.municity.controller;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import ma.municity.service.ReservationRefusee;
import ma.municity.service.ReservationService;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.mockito.Mockito.*;

class ReservationServletTest {
    private final ReservationServlet servlet = new ReservationServlet();
    private final HttpServletRequest request = mock(HttpServletRequest.class);
    private final HttpServletResponse response = mock(HttpServletResponse.class);
    private final HttpSession session = mock(HttpSession.class);
    private final RequestDispatcher view = mock(RequestDispatcher.class);
    private final UUID citoyen = UUID.randomUUID();
    private final UUID creneau = UUID.randomUUID();

    ReservationServletTest() {
        servlet.service = mock(ReservationService.class);
        when(request.getRequestDispatcher("/WEB-INF/reservation.jsp")).thenReturn(view);
    }

    private void connecter() {
        when(request.getUserPrincipal()).thenReturn(() -> "test-a");
        when(servlet.service.citoyenId("test-a")).thenReturn(citoyen);
        when(request.getSession()).thenReturn(session);
        when(request.getSession(false)).thenReturn(session);
        when(session.getAttribute("reservation.csrf")).thenReturn("jeton");
        when(request.getParameter("csrf")).thenReturn("jeton");
        when(request.getParameter("creneau")).thenReturn(creneau.toString());
    }

    @Test
    void actualiserLaConfirmationNeRejouePasLaReservation() throws Exception {
        connecter();
        UUID reference = UUID.randomUUID();
        when(request.getContextPath()).thenReturn("/municity");
        when(request.getParameter("citoyen")).thenReturn(UUID.randomUUID().toString());
        when(servlet.service.reserver(citoyen, creneau)).thenReturn(reference);
        servlet.doPost(request, response);
        verify(response).setStatus(303);
        verify(response).setHeader("Location", "/municity/rendez-vous?reservation=" + reference);

        when(request.getParameter("reservation")).thenReturn(reference.toString());
        when(servlet.service.creneauReserve(reference, citoyen)).thenReturn(creneau);
        servlet.doGet(request, response);
        servlet.doGet(request, response);
        verify(request, times(2)).setAttribute("confirmation", reference);
        verify(view, times(2)).forward(request, response);
        verify(servlet.service, times(1)).reserver(any(), any());
    }

    @Test
    void conflitAfficheLesDisponibilitesActualisees() throws Exception {
        connecter();
        when(servlet.service.reserver(citoyen, creneau)).thenThrow(
                new ReservationRefusee(ReservationRefusee.Motif.CRENEAU_COMPLET, "Créneau complet"));
        servlet.doPost(request, response);
        verify(response).setStatus(409);
        verify(request).setAttribute("erreur", "Créneau complet");
        verify(servlet.service).creneauxAVenir(citoyen);
        verify(view).forward(request, response);
    }

    @Test
    void visiteurPeutConsulterMaisPasReserver() throws Exception {
        servlet.doGet(request, response);
        verify(servlet.service).creneauxAVenir(null);
        verify(request, never()).getSession();
        servlet.doPost(request, response);
        verify(response).sendError(403);
        verify(servlet.service, never()).reserver(any(), any());
    }

    @Test
    void unSujetNonAssocieNePeutPasUtiliserUnIdentifiantDuFormulaire() throws Exception {
        connecter();
        when(request.getUserPrincipal()).thenReturn(() -> "non-associe");
        when(request.getParameter("citoyen")).thenReturn(citoyen.toString());
        servlet.doPost(request, response);
        verify(response).sendError(403);
        verify(servlet.service, never()).reserver(any(), any());
    }

    @Test
    void rejetteJetonInvalideEtCreneauMalForme() throws Exception {
        connecter();
        when(request.getParameter("csrf")).thenReturn("faux", "jeton");
        when(request.getParameter("creneau")).thenReturn("invalide");
        servlet.doPost(request, response);
        servlet.doPost(request, response);
        verify(response).sendError(403);
        verify(response).sendError(400);
        verify(servlet.service, never()).reserver(any(), any());
    }

    @Test
    void uneReferenceExterneNeDivulgueRien() throws Exception {
        connecter();
        when(request.getParameter("reservation")).thenReturn(UUID.randomUUID().toString());
        servlet.doGet(request, response);
        verify(response).sendError(404);
        verifyNoInteractions(view);
    }
}
