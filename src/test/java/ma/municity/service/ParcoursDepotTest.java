package ma.municity.service;

import jakarta.ejb.SessionContext;
import ma.municity.dto.Depot.*;
import org.junit.jupiter.api.*;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ParcoursDepotTest {
    private final ParcoursDepot depot = new ParcoursDepot();
    private final Demarche demarche = new Demarche(UUID.randomUUID(), "ACTE", "Acte", "État civil", 1, BigDecimal.TEN, 3);
    private final Annexe annexe = new Annexe(UUID.randomUUID(), "Centre", "Meknès");
    private final Type type = new Type(UUID.randomUUID(), "Attestation", true);
    private final Citoyen citoyen = new Citoyen(UUID.randomUUID(), "Amal", "Test", "amal@example.test");

    @BeforeEach
    void preparer(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dossier) {
        depot.stockage = new StockagePieces(dossier);
        depot.contexte = mock(SessionContext.class);
        when(depot.contexte.getCallerPrincipal()).thenReturn(() -> "amal");
        depot.service = mock(DepotService.class);
        when(depot.service.demarches()).thenReturn(List.of(demarche));
        when(depot.service.annexes()).thenReturn(List.of(annexe));
        when(depot.service.demandeur()).thenReturn(citoyen);
        when(depot.service.types(demarche.id())).thenReturn(List.of(type));
    }

    private void agir(String action) {
        Vue v = depot.vue();
        depot.naviguer(v.depot(), v.version(), action, demarche.id(), annexe.id(), "Ma demande");
    }

    private void atteindrePieces() {
        for (int i = 0; i < 3; ++i) agir("suivant");
        assertEquals(4, depot.vue().etape());
    }

    private void joindre(LocalDate date) throws Exception {
        var v = depot.vue();
        depot.joindre(v.depot(), v.version(), type.id(), date, "justificatif.png", "image/png",
                new ByteArrayInputStream(FormatPieceTest.image("png")));
    }

    @Test
    void retourConserveSaisiePiecesEtPrixPuisDoubleConfirmation() throws Exception {
        atteindrePieces();
        joindre(null);
        agir("retour");
        assertEquals("Ma demande", depot.vue().informations());
        agir("suivant");
        assertEquals(1, depot.vue().pieces().size());
        agir("suivant");
        assertEquals(BigDecimal.TEN, depot.vue().demarche().frais());
        agir("suivant");
        Vue avant = depot.vue();
        assertEquals(6, avant.etape());
        Recu recu = new Recu("MC-TEST", LocalDate.now().plusDays(3));
        when(depot.service.confirmer(any(), anyList())).thenReturn(recu);
        agir("confirmer");
        depot.naviguer(avant.depot(), avant.version(), "confirmer", null, null, null);
        assertEquals(recu, depot.vue().recu());
        verify(depot.service, times(1)).confirmer(any(), anyList());
        agir("recommencer");
        assertEquals(1, depot.vue().etape());
        assertNotEquals(avant.depot(), depot.vue().depot());
        assertThrows(DepotRefuse.class, () -> depot.naviguer(avant.depot(), avant.version(), "confirmer", null, null, null));
    }

    @Test
    void interditSautEtRejeuAncienneEtape() {
        Vue avant = depot.vue();
        assertThrows(DepotRefuse.class, () -> agir("confirmer"));
        assertThrows(DepotRefuse.class, () -> agir("retour"));
        agir("suivant");
        assertThrows(DepotRefuse.class, () -> depot.naviguer(avant.depot(), avant.version(), "suivant", null, null, null));
        assertEquals(2, depot.vue().etape());
        assertEquals(citoyen, depot.vue().citoyen());
        verify(depot.service, never()).confirmer(any(), anyList());
    }

    @Test
    void refusePieceManquantePerimeeEtRetiree() throws Exception {
        atteindrePieces();
        assertEquals("manquante", assertThrows(DepotRefuse.class, () -> agir("suivant")).getMessage());
        assertEquals("expiree", assertThrows(DepotRefuse.class, () -> joindre(LocalDate.of(2000, 1, 1))).getMessage());
        joindre(null);
        var v = depot.vue();
        depot.naviguer(v.depot(), v.version(), "retirer", type.id(), null, null);
        assertTrue(depot.vue().pieces().isEmpty());
        assertThrows(DepotRefuse.class, () -> agir("suivant"));
    }

    @Test
    void refuseSujetDifferentOuRoleExclu() {
        depot.vue();
        when(depot.contexte.getCallerPrincipal()).thenReturn(() -> "bilal");
        assertEquals(403, assertThrows(DepotRefuse.class, depot::vue).statut());
        when(depot.contexte.getCallerPrincipal()).thenReturn(() -> "amal");
        when(depot.contexte.isCallerInRole("ADMIN")).thenReturn(true);
        assertEquals(403, assertThrows(DepotRefuse.class, depot::vue).statut());
    }
}
