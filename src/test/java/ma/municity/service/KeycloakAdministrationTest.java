package ma.municity.service;

import jakarta.json.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class KeycloakAdministrationTest {
    @Test
    void rechercheExacteSansCompteTechnique() {
        assertEquals("agent-test", KeycloakAdministration.identifiant("agent-test"));
        for (String login : List.of("service-account-app", "SERVICE-account-app", "", "abc?exact=false")) {
            var refus = assertThrows(AdministrationRefusee.class, () -> KeycloakAdministration.identifiant(login));
            assertEquals(400, refus.statut());
        }
    }

    @Test
    void refuseModificationDeSoiMemeEtDesComptesTechniquesMemeParId() {
        UUID id = UUID.randomUUID();
        var compte = mock(JsonObject.class);
        when(compte.getString("username")).thenReturn("agent-test");
        KeycloakAdministration.verifierModification(id.toString(), compte, "autre");
        for (String auteur : List.of("AGENT-test", id.toString())) {
            var refus = assertThrows(AdministrationRefusee.class,
                    () -> KeycloakAdministration.verifierModification(id.toString(), compte, auteur));
            assertEquals(403, refus.statut());
        }
        when(compte.containsKey("serviceAccountClientId")).thenReturn(true);
        assertThrows(AdministrationRefusee.class,
                () -> KeycloakAdministration.verifierModification(id.toString(), compte, "autre"));
    }
}
