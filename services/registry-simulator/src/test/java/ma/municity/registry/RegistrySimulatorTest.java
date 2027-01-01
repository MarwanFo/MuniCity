package ma.municity.registry;

import jakarta.xml.ws.Endpoint;
import jakarta.xml.ws.Service;
import ma.municity.registry.model.HouseholdSituation;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.xml.namespace.QName;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URI;

import static org.junit.jupiter.api.Assertions.*;

class RegistrySimulatorTest {

    private static Endpoint endpoint;
    private static NationalRegistryService client;

    @BeforeAll
    static void startServer() throws Exception {
        int port;
        try (ServerSocket s = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            port = s.getLocalPort();
        }
        String url = "http://127.0.0.1:" + port + "/ws/registry";
        endpoint = Endpoint.publish(url, new NationalRegistryEndpoint(200L));

        Service svc = Service.create(
                URI.create(url + "?wsdl").toURL(),
                new QName("http://registry.municity.ma/", "NationalRegistryService"));
        client = svc.getPort(
                new QName("http://registry.municity.ma/", "NationalRegistryPort"),
                NationalRegistryService.class);
    }

    @AfterAll
    static void stopServer() {
        if (endpoint != null) {
            endpoint.stop();
        }
    }

    @Test
    void returnsKnownAndUnknownHouseholdsOverSoap() {
        HouseholdSituation known = client.getHouseholdSituation("foy-42");
        assertTrue(known.isFound());
        assertEquals("foy-42", known.getHouseholdId());
        assertEquals("SOCIAL_AID", known.getCategory());
        assertTrue(known.isExemptionEligible());

        HouseholdSituation unknown = client.getHouseholdSituation("foy-inconnu-999");
        assertFalse(unknown.isFound());
        assertEquals("UNKNOWN", unknown.getCategory());
        assertFalse(unknown.isExemptionEligible());
    }
}

